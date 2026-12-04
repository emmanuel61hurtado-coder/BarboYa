package com.barboya.orders;

import com.barboya.common.ApiException;
import com.barboya.finance.LedgerService;
import com.barboya.products.Product;
import com.barboya.products.ProductRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reglas comunes de cambio de estado: validacion, historial, existencias y avisos. */
@Component
class OrderLifecycle {

    private static final int MAX_PIN_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderEventRepository events;
    private final OrderItemRepository items;
    private final ProductRepository products;
    private final ApplicationEventPublisher publisher;
    private final LedgerService ledger;
    private final Clock clock;
    private final ServicePeriodRepository services;

    OrderLifecycle(OrderEventRepository events, OrderItemRepository items, ProductRepository products,
                   ApplicationEventPublisher publisher, LedgerService ledger, Clock clock,
                   ServicePeriodRepository services) {
        this.services = services;
        this.ledger = ledger;
        this.events = events;
        this.items = items;
        this.products = products;
        this.publisher = publisher;
        this.clock = clock;
    }

    int maxPinAttempts() {
        return MAX_PIN_ATTEMPTS;
    }

    String newPin() {
        return "%04d".formatted(RANDOM.nextInt(10_000));
    }

    void require(CustomerOrder order, OrderStatus... allowed) {
        if (!Arrays.asList(allowed).contains(order.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_TRANSITION",
                    "El pedido ya cambio de estado; actualiza la pantalla");
        }
    }

    void move(CustomerOrder order, OrderStatus next, UUID merchantId, UUID actorId, String note) {
        order.setStatus(next);
        // Un pedido para despues se ofrece cuando se acerca su hora, no ahora
        boolean offered = next == OrderStatus.PREPARING && order.getCourierId() == null
                && order.getFulfillment() == CustomerOrder.Fulfillment.COURIER && order.getScheduledFor() == null;
        if (OrderStatus.FINISHED.contains(next)) {
            endService(order, next == OrderStatus.DELIVERED ? ServicePeriod.Outcome.DELIVERED
                    : next == OrderStatus.FAILED ? ServicePeriod.Outcome.FAILED : ServicePeriod.Outcome.CANCELLED);
        }
        if (next == OrderStatus.REJECTED || next == OrderStatus.CANCELLED || next == OrderStatus.FAILED) {
            order.setStatusReason(note);
        }
        if (next == OrderStatus.PREPARING) {
            order.setOfferedAt(clock.instant());
        }
        record(order, merchantId, actorId, note);
        announce(order, merchantId, actorId, offered);
    }

    /** Para quienes deban enterarse del nuevo estado. */
    void announce(CustomerOrder order, UUID merchantId, UUID actorId, boolean offeredToCouriers) {
        publisher.publishEvent(new OrderStatusChanged(order.getId(), order.getNumber(), order.getStatus(),
                order.getFulfillment() == CustomerOrder.Fulfillment.PICKUP, offeredToCouriers, order.getCustomerId(),
                merchantId, order.getCourierId(), actorId));
    }

    /** Anota el hecho y avisa en vivo cuando la transaccion quede confirmada. */
    void record(CustomerOrder order, UUID merchantId, UUID actorId, String note) {
        Instant now = clock.instant();
        order.setUpdatedAt(now);
        events.save(new OrderEvent(order.getId(), order.getStatus(), actorId, note, now));
        publisher.publishEvent(new OrderChanged(order.getId(), order.getCustomerId(), merchantId,
                order.getCourierId(), order.getFulfillment() == CustomerOrder.Fulfillment.COURIER));
    }

    /** Quita el domiciliario para que otra persona pueda tomar el pedido. */
    void unassign(CustomerOrder order, UUID merchantId, UUID actorId, String note) {
        endService(order, ServicePeriod.Outcome.RELEASED);
        order.setCourierId(null);
        order.setAssignedAt(null);
        order.setOfferedAt(clock.instant());
        order.setPickupCode(null);
        order.setPickupAttempts(0);
        record(order, merchantId, actorId, note);
    }

    /** Empieza a contar el tiempo de servicio de quien tomo el pedido. */
    void startService(CustomerOrder order) {
        // Se guarda ya: si hubo un periodo anterior de este pedido, esta cerrado
        services.saveAndFlush(new ServicePeriod(order.getCourierId(), order.getId(), clock.instant()));
    }

    private void endService(CustomerOrder order, ServicePeriod.Outcome outcome) {
        services.findByOrderIdAndEndedAtIsNull(order.getId()).ifPresent(period -> {
            period.close(outcome, clock.instant());
            services.saveAndFlush(period);
        });
    }

    boolean matches(String expected, String received) {
        return expected != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII), received.getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * Solo el PIN del cliente marca la entrega. Quien llame debe usar
     * {@code noRollbackFor} para que los intentos fallidos queden contados.
     */
    void confirmDelivery(CustomerOrder order, UUID merchantId, UUID actorId, String pin) {
        if (order.getPinAttempts() >= MAX_PIN_ATTEMPTS) {
            throw new ApiException(HttpStatus.CONFLICT, "PIN_LOCKED",
                    "Demasiados intentos. Pide al cliente que genere un PIN nuevo");
        }
        if (!matches(order.getDeliveryPin(), pin)) {
            order.setPinAttempts(order.getPinAttempts() + 1);
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_PIN", "PIN incorrecto");
        }
        order.setDeliveredAt(clock.instant());
        move(order, OrderStatus.DELIVERED, merchantId, actorId, "Entrega confirmada con PIN");
        publisher.publishEvent(new OrderDelivered(order.getId(), order.getTotalCop(), order.getDeliveredAt()));
        // La comision se causa al entregar, en la misma transaccion
        ledger.chargeCommission(merchantId, order.getId(), order.getMerchantCommissionCop());
        if (order.getCourierId() != null) {
            ledger.chargeCommission(order.getCourierId(), order.getId(), order.getCourierCommissionCop());
        }
    }

    /** Devuelve al inventario lo reservado por un pedido que no se entregara. */
    void releaseStock(CustomerOrder order) {
        List<OrderItem> lines = items.findByOrderIdInOrderByName(List.of(order.getId()));
        Map<UUID, Product> locked = products.lockAll(lines.stream().map(OrderItem::getProductId).toList())
                .stream().collect(Collectors.toMap(Product::getId, Function.identity()));
        Instant now = clock.instant();
        for (OrderItem line : lines) {
            Product product = locked.get(line.getProductId());
            product.putBack(line.getQuantity());
            product.setUpdatedAt(now);
        }
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Pedido no encontrado");
    }
}

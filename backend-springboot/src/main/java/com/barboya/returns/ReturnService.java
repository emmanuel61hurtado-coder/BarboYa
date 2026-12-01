package com.barboya.returns;

import com.barboya.common.ApiException;
import com.barboya.common.BusinessDays;
import com.barboya.common.Colombia;
import com.barboya.finance.LedgerService;
import com.barboya.orders.OrderAccess;
import com.barboya.returns.OrderReturn.Reason;
import com.barboya.returns.OrderReturn.Status;
import com.barboya.returns.ReturnDtos.Available;
import com.barboya.returns.ReturnDtos.Choice;
import com.barboya.returns.ReturnDtos.Line;
import com.barboya.returns.ReturnDtos.NewReturn;
import com.barboya.returns.ReturnDtos.OrderReturns;
import com.barboya.returns.ReturnDtos.Refund;
import com.barboya.returns.ReturnDtos.ReturnPage;
import com.barboya.returns.ReturnDtos.ReturnView;
import com.barboya.returns.ReturnDtos.Step;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Devoluciones de pedidos en efectivo. BarboYa no mueve el dinero: registra la
 * solicitud, la respuesta y el reintegro, y cuando el cliente confirma abona al
 * comercio la comision de lo devuelto con un asiento nuevo.
 */
@Service
@Transactional
public class ReturnService {

    /**
     * La ley da 5 dias habiles para retractarse y aqui no se descuentan festivos:
     * se dan 7 para no cerrar nunca antes del plazo legal.
     */
    static final int WINDOW_BUSINESS_DAYS = 7;
    static final int RESPONSE_BUSINESS_DAYS = 15;
    /** Plazo maximo para devolver el dinero en comercio electronico. */
    static final Duration REFUND_WINDOW = Duration.ofDays(15);
    /** Lo que ya no se puede volver a pedir devolver. */
    private static final EnumSet<Status> TAKEN =
            EnumSet.of(Status.REQUESTED, Status.ACCEPTED, Status.REFUNDED, Status.CONFIRMED, Status.DISPUTED);

    private final OrderReturnRepository returns;
    private final ReturnItemRepository lines;
    private final ReturnEventRepository history;
    private final OrderAccess orders;
    private final LedgerService ledger;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ReturnService(OrderReturnRepository returns, ReturnItemRepository lines, ReturnEventRepository history,
                         OrderAccess orders, LedgerService ledger, ApplicationEventPublisher events, Clock clock) {
        this.returns = returns;
        this.lines = lines;
        this.history = history;
        this.orders = orders;
        this.ledger = ledger;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public OrderReturns forOrder(UUID customerId, UUID orderId) {
        OrderAccess.Sale sale = requireOwnSale(customerId, orderId);
        List<OrderReturn> requests = returns.findByOrderIdOrderByCreatedAt(orderId);
        Instant openUntil = openUntil(sale);
        List<Available> available = available(sale, requests);
        boolean busy = requests.stream().anyMatch(r -> OrderReturn.OPEN.contains(r.getStatus()));
        List<Reason> reasons = openUntil == null || busy || available.isEmpty() ? List.of() : reasons(sale);
        return new OrderReturns(reasons, openUntil, sale.deliveryFeeCop(), available, views(requests));
    }

    public ReturnView request(UUID customerId, UUID orderId, NewReturn data) {
        // El pedido se bloquea: dos solicitudes simultaneas se revisan una tras otra
        orders.lock(orderId);
        OrderAccess.Sale sale = requireOwnSale(customerId, orderId);
        List<OrderReturn> earlier = returns.findByOrderIdOrderByCreatedAt(orderId);
        if (openUntil(sale) == null) {
            throw conflict("RETURN_CLOSED", "El plazo para pedir la devolucion ya termino; abre un caso en Soporte");
        }
        if (earlier.stream().anyMatch(r -> OrderReturn.OPEN.contains(r.getStatus()))) {
            throw conflict("RETURN_IN_PROGRESS", "Ya hay una devolucion en tramite para este pedido");
        }
        if (!reasons(sale).contains(data.reason())) {
            throw conflict("REASON_UNAVAILABLE",
                    "La comida y otros productos perecederos no admiten retracto");
        }
        Map<UUID, Available> left = available(sale, earlier).stream()
                .collect(Collectors.toMap(Available::itemId, a -> a));
        Map<UUID, Integer> chosen = new HashMap<>();
        data.items().forEach(c -> chosen.merge(c.itemId(), c.quantity(), Integer::sum));
        int products = 0;
        for (var choice : chosen.entrySet()) {
            Available item = left.get(choice.getKey());
            if (item == null || choice.getValue() > item.quantity()) {
                throw conflict("INVALID_ITEMS", "Revisa los productos y cantidades que quieres devolver");
            }
            products += item.unitPriceCop() * choice.getValue();
        }
        if (products == 0) {
            throw conflict("INVALID_ITEMS", "Elige al menos un producto");
        }
        // Devolver todo el pedido incluye lo pagado por el domicilio
        int amount = products == sale.subtotalCop() ? products + sale.deliveryFeeCop() : products;
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, Colombia.ZONE);
        OrderReturn saved = returns.saveAndFlush(new OrderReturn(orderId, customerId, sale.merchantId(),
                data.reason(), data.detail().trim(), amount, products,
                BusinessDays.deadline(today, RESPONSE_BUSINESS_DAYS), now.plus(REFUND_WINDOW), now));
        lines.saveAll(chosen.entrySet().stream()
                .map(c -> {
                    Available item = left.get(c.getKey());
                    return new ReturnItem(saved.getId(), item.itemId(), item.name(), c.getValue(),
                            item.unitPriceCop() * c.getValue());
                })
                .toList());
        record(saved, customerId, saved.getDetail());
        return view(saved);
    }

    public ReturnView cancel(UUID customerId, UUID id) {
        OrderReturn request = ownedByCustomer(customerId, id, Status.REQUESTED);
        request.move(Status.CANCELLED, clock.instant());
        record(request, customerId, null);
        return view(request);
    }

    /** Tambien tras un reclamo: el dinero pudo llegar despues. */
    public ReturnView confirm(UUID customerId, UUID id) {
        OrderReturn request = ownedByCustomer(customerId, id, Status.REFUNDED, Status.DISPUTED);
        request.move(Status.CONFIRMED, clock.instant());
        OrderAccess.Sale sale = orders.sale(request.getOrderId()).orElseThrow();
        // Comision proporcional a los productos devueltos, redondeada hacia abajo
        long credit = (long) sale.merchantCommissionCop() * request.getItemsCop() / sale.subtotalCop();
        ledger.creditReturn(request.getMerchantId(), request.getOrderId(), (int) credit,
                "Devolucion " + request.getNumber() + " del pedido " + sale.number());
        record(request, customerId, null);
        return view(request);
    }

    /** Si el comercio dice que pago y no llego, o si acepto y dejo vencer el plazo. */
    public ReturnView dispute(UUID customerId, UUID id, String note) {
        OrderReturn request = ownedByCustomer(customerId, id, Status.REFUNDED, Status.ACCEPTED);
        if (request.getStatus() == Status.ACCEPTED && !clock.instant().isAfter(request.getRefundDueAt())) {
            throw conflict("REFUND_NOT_DUE", "El comercio todavia esta en plazo para devolver el dinero");
        }
        request.move(Status.DISPUTED, clock.instant());
        record(request, customerId, note.trim());
        return view(request);
    }

    @Transactional(readOnly = true)
    public ReturnPage received(UUID merchantId, boolean open, int page) {
        // Lo reclamado sigue pendiente para el comercio hasta que el cliente confirme
        EnumSet<Status> pending = EnumSet.copyOf(OrderReturn.OPEN);
        pending.add(Status.DISPUTED);
        Page<OrderReturn> result = returns.findByMerchantIdAndStatusIn(merchantId,
                open ? pending : EnumSet.complementOf(pending),
                PageRequest.of(Math.max(page, 0), 20, Sort.by("createdAt").descending()));
        return new ReturnPage(views(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements());
    }

    public ReturnView accept(UUID merchantId, UUID id) {
        OrderReturn request = ownedByMerchant(merchantId, id, Status.REQUESTED);
        request.move(Status.ACCEPTED, clock.instant());
        record(request, merchantId, null);
        return view(request);
    }

    public ReturnView reject(UUID merchantId, UUID id, String reason) {
        OrderReturn request = ownedByMerchant(merchantId, id, Status.REQUESTED);
        request.answer(reason.trim());
        request.move(Status.REJECTED, clock.instant());
        record(request, merchantId, reason.trim());
        return view(request);
    }

    public ReturnView refund(UUID merchantId, UUID id, Refund data) {
        OrderReturn request = ownedByMerchant(merchantId, id, Status.ACCEPTED);
        String reference = data.reference() == null || data.reference().isBlank() ? null : data.reference().trim();
        if (data.method() != OrderReturn.Method.CASH && reference == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFERENCE_REQUIRED",
                    "Escribe el numero de comprobante de la transferencia");
        }
        request.refunded(data.method(), reference);
        request.move(Status.REFUNDED, clock.instant());
        record(request, merchantId, null);
        return view(request);
    }

    private void record(OrderReturn request, UUID actorId, String note) {
        returns.flush();
        history.save(new ReturnEvent(request.getId(), request.getStatus(), actorId, note, clock.instant()));
        events.publishEvent(new ReturnChanged(request.getOrderId(), orderNumber(request.getOrderId()),
                request.getStatus(), request.getCustomerId(), request.getMerchantId(), actorId, note));
    }

    private OrderReturn ownedByCustomer(UUID customerId, UUID id, Status... expected) {
        return require(returns.lockById(id).filter(r -> r.getCustomerId().equals(customerId)).orElse(null),
                expected);
    }

    private OrderReturn ownedByMerchant(UUID merchantId, UUID id, Status expected) {
        return require(returns.lockById(id).filter(r -> r.getMerchantId().equals(merchantId)).orElse(null),
                expected);
    }

    private static OrderReturn require(OrderReturn request, Status... expected) {
        if (request == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RETURN_NOT_FOUND", "Devolucion no encontrada");
        }
        if (!Arrays.asList(expected).contains(request.getStatus())) {
            throw conflict("INVALID_TRANSITION", "La devolucion ya cambio de estado; actualiza la pantalla");
        }
        return request;
    }

    private static List<Reason> reasons(OrderAccess.Sale sale) {
        return Arrays.stream(Reason.values())
                .filter(reason -> reason != Reason.RETRACT || !sale.perishable())
                .toList();
    }

    private Instant openUntil(OrderAccess.Sale sale) {
        if (sale.deliveredAt() == null) {
            return null;
        }
        Instant limit = BusinessDays.deadline(LocalDate.ofInstant(sale.deliveredAt(), Colombia.ZONE),
                WINDOW_BUSINESS_DAYS);
        return clock.instant().isBefore(limit) ? limit : null;
    }

    private List<Available> available(OrderAccess.Sale sale, List<OrderReturn> requests) {
        List<UUID> counted = requests.stream().filter(r -> TAKEN.contains(r.getStatus()))
                .map(OrderReturn::getId).toList();
        Map<UUID, Integer> used = lines.findByReturnIdIn(counted).stream().collect(
                Collectors.toMap(ReturnItem::getOrderItemId, ReturnItem::getQuantity, Integer::sum));
        return sale.items().stream()
                .map(i -> new Available(i.id(), i.name(), i.quantity() - used.getOrDefault(i.id(), 0),
                        i.unitPriceCop()))
                .filter(a -> a.quantity() > 0)
                .toList();
    }

    private OrderAccess.Sale requireOwnSale(UUID customerId, UUID orderId) {
        return orders.sale(orderId).filter(s -> s.customerId().equals(customerId)).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Pedido no encontrado"));
    }

    private long orderNumber(UUID orderId) {
        return orders.sale(orderId).orElseThrow().number();
    }

    private ReturnView view(OrderReturn request) {
        return views(List.of(request)).getFirst();
    }

    private List<ReturnView> views(List<OrderReturn> list) {
        List<UUID> ids = list.stream().map(OrderReturn::getId).toList();
        Map<UUID, List<ReturnItem>> items = lines.findByReturnIdIn(ids).stream()
                .collect(Collectors.groupingBy(ReturnItem::getReturnId));
        Map<UUID, List<ReturnEvent>> steps = history.findByReturnIdInOrderBySequence(ids).stream()
                .collect(Collectors.groupingBy(ReturnEvent::getReturnId));
        return list.stream()
                .map(r -> new ReturnView(r.getId(), r.getNumber(), r.getOrderId(), orderNumber(r.getOrderId()),
                        r.getReason(), r.getDetail(), r.getStatus(), r.getAmountCop(), r.getResponse(),
                        r.getRefundMethod(), r.getRefundReference(), r.getRespondDueAt(), r.getRefundDueAt(),
                        r.getCreatedAt(),
                        items.getOrDefault(r.getId(), List.of()).stream()
                                .map(i -> new Line(i.getName(), i.getQuantity(), i.getAmountCop())).toList(),
                        steps.getOrDefault(r.getId(), List.of()).stream()
                                .map(e -> new Step(e.getStatus(), e.getNote(), e.getCreatedAt())).toList()))
                .toList();
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}

package com.barboya.settlements;

import com.barboya.common.ApiException;
import com.barboya.orders.OrderAccess;
import com.barboya.orders.OrderStatus;
import com.barboya.orders.OrderStatusChanged;
import com.barboya.settlements.Settlement.Status;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * El domiciliario paga el pedido al recogerlo. Si no se logra entregar, el
 * comercio debe devolverle ese valor: aqui se registra y se confirma. BarboYa no
 * mueve el dinero.
 */
@Service
@Transactional
public class SettlementService {

    /** Plazo del comercio antes de que el domiciliario pueda pedir ayuda. */
    static final Duration GRACE = Duration.ofHours(24);

    public record View(
            UUID id, UUID orderId, long orderNumber, boolean asCourier, int amountCop, Status status,
            Settlement.Method method, String reference, String note, boolean canDispute, Instant createdAt) {
    }

    private final SettlementRepository settlements;
    private final SettlementEventRepository history;
    private final OrderAccess orders;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SettlementService(SettlementRepository settlements, SettlementEventRepository history, OrderAccess orders,
                             ApplicationEventPublisher events, Clock clock) {
        this.settlements = settlements;
        this.history = history;
        this.orders = orders;
        this.events = events;
        this.clock = clock;
    }

    @EventListener
    public void onOrderFailed(OrderStatusChanged event) {
        if (event.status() != OrderStatus.FAILED || event.courierId() == null
                || settlements.existsByOrderId(event.orderId())) {
            return;
        }
        OrderAccess.Sale sale = orders.sale(event.orderId()).orElseThrow();
        Settlement created = settlements.save(new Settlement(event.orderId(), event.courierId(), event.merchantId(),
                sale.subtotalCop(), clock.instant()));
        record(created, null, null);
    }

    @Transactional(readOnly = true)
    public List<View> mine(UUID userId) {
        return settlements.involving(userId, PageRequest.of(0, 100)).stream().map(s -> view(s, userId)).toList();
    }

    public View pay(UUID merchantId, UUID id, Settlement.Method method, String reference) {
        Settlement settlement = require(settlements.lockById(id)
                .filter(s -> s.getMerchantId().equals(merchantId)).orElse(null), Status.PENDING, Status.DISPUTED);
        String proof = reference == null || reference.isBlank() ? null : reference.trim();
        if (method != Settlement.Method.CASH && proof == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REFERENCE_REQUIRED",
                    "Escribe el numero de comprobante de la transferencia");
        }
        settlement.paidWith(method, proof);
        settlement.move(Status.PAID, null, clock.instant());
        record(settlement, merchantId, null);
        return view(settlement, merchantId);
    }

    public View confirm(UUID courierId, UUID id) {
        Settlement settlement = require(owned(courierId, id), Status.PENDING, Status.PAID, Status.DISPUTED);
        settlement.move(Status.CONFIRMED, null, clock.instant());
        record(settlement, courierId, null);
        return view(settlement, courierId);
    }

    public View dispute(UUID courierId, UUID id, String note) {
        Settlement settlement = require(owned(courierId, id), Status.PENDING, Status.PAID);
        if (!canDispute(settlement)) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_DUE",
                    "El comercio todavia esta en plazo para devolver el dinero");
        }
        settlement.move(Status.DISPUTED, note.trim(), clock.instant());
        record(settlement, courierId, note.trim());
        return view(settlement, courierId);
    }

    private boolean canDispute(Settlement s) {
        return s.getStatus() == Status.PAID
                || s.getStatus() == Status.PENDING && clock.instant().isAfter(s.getCreatedAt().plus(GRACE));
    }

    private Settlement owned(UUID courierId, UUID id) {
        return settlements.lockById(id).filter(s -> s.getCourierId().equals(courierId)).orElse(null);
    }

    private static Settlement require(Settlement settlement, Status... allowed) {
        if (settlement == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SETTLEMENT_NOT_FOUND", "Reintegro no encontrado");
        }
        if (!Arrays.asList(allowed).contains(settlement.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_TRANSITION",
                    "El reintegro ya cambio de estado; actualiza la pantalla");
        }
        return settlement;
    }

    private void record(Settlement s, UUID actorId, String note) {
        settlements.flush();
        history.save(new SettlementEvent(s.getId(), s.getStatus(), actorId, note, clock.instant()));
        events.publishEvent(new SettlementChanged(s.getOrderId(), number(s), s.getStatus(), s.getCourierId(),
                s.getMerchantId(), actorId, note));
    }

    private long number(Settlement s) {
        return orders.sale(s.getOrderId()).orElseThrow().number();
    }

    private View view(Settlement s, UUID viewer) {
        boolean asCourier = s.getCourierId().equals(viewer);
        return new View(s.getId(), s.getOrderId(), number(s), asCourier, s.getAmountCop(), s.getStatus(),
                s.getMethod(), s.getReference(), s.getNote(), asCourier && canDispute(s), s.getCreatedAt());
    }
}

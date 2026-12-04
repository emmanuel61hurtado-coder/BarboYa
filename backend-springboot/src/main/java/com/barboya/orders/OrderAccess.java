package com.barboya.orders;

import com.barboya.businesses.Business;
import com.barboya.businesses.BusinessRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Lo que otros modulos pueden preguntar sobre quien participa en un pedido. */
@Component
@Transactional(readOnly = true)
public class OrderAccess {

    private final OrderRepository orders;
    private final BusinessRepository businesses;

    private final OrderItemRepository items;

    OrderAccess(OrderRepository orders, BusinessRepository businesses, OrderItemRepository items) {
        this.items = items;
        this.orders = orders;
        this.businesses = businesses;
    }

    /** {@code courierId} es nulo si no hubo domiciliario de BarboYa. */
    public record Parties(UUID customerId, UUID businessId, UUID courierId, boolean delivered, Instant deliveredAt) {
    }

    public Optional<Parties> parties(UUID orderId) {
        return orders.findById(orderId).map(o -> new Parties(o.getCustomerId(), o.getBusinessId(), o.getCourierId(),
                o.getStatus() == OrderStatus.DELIVERED, o.getDeliveredAt()));
    }

    public record SoldItem(UUID id, String name, int quantity, int unitPriceCop) {
    }

    /** Lo necesario para tramitar una devolucion. {@code deliveredAt} es nulo si no se entrego. */
    public record Sale(long number, UUID customerId, UUID merchantId, boolean perishable, Instant deliveredAt,
                       int subtotalCop, int deliveryFeeCop, int merchantCommissionCop, List<SoldItem> items) {
    }

    public Optional<Sale> sale(UUID orderId) {
        return orders.findById(orderId).flatMap(o -> businesses.findById(o.getBusinessId())
                .map(b -> new Sale(o.getNumber(), o.getCustomerId(), b.getOwnerId(),
                        b.getCategory() == Business.Category.RESTAURANT || b.getCategory() == Business.Category.BAKERY,
                        o.getStatus() == OrderStatus.DELIVERED ? o.getDeliveredAt() : null, o.getSubtotalCop(),
                        o.getDeliveryFeeCop(), o.getMerchantCommissionCop(),
                        items.findByOrderIdInOrderByName(List.of(orderId)).stream()
                                .map(i -> new SoldItem(i.getId(), i.getName(), i.getQuantity(), i.getUnitPriceCop()))
                                .toList())));
    }

    /** Hasta que termine la transaccion, nadie mas cambia ni solicita nada sobre ese pedido. */
    @Transactional
    public void lock(UUID orderId) {
        orders.lockById(orderId);
    }

    /** Quienes pueden conversar sobre un pedido. */
    public record Room(long number, boolean active, Instant deliveredAt, UUID customerId, UUID merchantId,
                       String businessName, UUID courierId) {
    }

    public Optional<Room> room(UUID orderId) {
        return orders.findById(orderId).flatMap(o -> businesses.findById(o.getBusinessId())
                .map(b -> new Room(o.getNumber(), OrderStatus.ACTIVE.contains(o.getStatus()),
                        o.getStatus() == OrderStatus.DELIVERED ? o.getDeliveredAt() : null, o.getCustomerId(),
                        b.getOwnerId(), b.getName(), o.getCourierId())));
    }

    /** Pedidos sin terminar en los que participa, como cliente, comercio o domiciliario. */
    public boolean hasActiveOrders(UUID userId) {
        return orders.countParticipating(userId, OrderStatus.ACTIVE) > 0;
    }

    /** Cliente, dueno del comercio o domiciliario asignado. */
    public boolean participates(UUID orderId, UUID userId) {
        return orders.findById(orderId)
                .filter(o -> userId.equals(o.getCustomerId()) || userId.equals(o.getCourierId())
                        || businesses.findById(o.getBusinessId())
                                .filter(b -> b.getOwnerId().equals(userId)).isPresent())
                .isPresent();
    }
}

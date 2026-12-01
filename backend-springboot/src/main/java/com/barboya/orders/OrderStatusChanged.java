package com.barboya.orders;

import java.util.UUID;

/**
 * Un pedido se creo o cambio de estado. {@code actorId} es nulo si lo hizo el sistema.
 */
public record OrderStatusChanged(UUID orderId, long number, OrderStatus status, boolean pickup,
                                 boolean offeredToCouriers, UUID customerId, UUID merchantId, UUID courierId,
                                 UUID actorId) {
}

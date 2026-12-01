package com.barboya.returns;

import java.util.UUID;

/** Una devolucion cambio; {@code actorId} es quien lo hizo. */
public record ReturnChanged(UUID orderId, long orderNumber, OrderReturn.Status status, UUID customerId,
                            UUID merchantId, UUID actorId, String note) {
}

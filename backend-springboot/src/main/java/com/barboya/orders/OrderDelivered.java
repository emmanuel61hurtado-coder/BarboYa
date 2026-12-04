package com.barboya.orders;

import java.time.Instant;
import java.util.UUID;

/** Un pedido quedo entregado, confirmado con el PIN del cliente. */
public record OrderDelivered(UUID orderId, int totalCop, Instant deliveredAt) {
}

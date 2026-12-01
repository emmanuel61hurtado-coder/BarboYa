package com.barboya.orders;

import java.util.UUID;

/** Un domiciliario tomo el pedido. */
public record CourierAssigned(UUID orderId, long number, UUID customerId, UUID merchantId) {
}

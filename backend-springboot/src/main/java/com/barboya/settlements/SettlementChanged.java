package com.barboya.settlements;

import java.util.UUID;

public record SettlementChanged(UUID orderId, long orderNumber, Settlement.Status status, UUID courierId,
                                UUID merchantId, UUID actorId, String note) {
}

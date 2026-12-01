package com.barboya.chat;

import java.util.UUID;

/** Hay un mensaje nuevo: avisar a quien lo recibe. No lleva el texto. */
public record ChatMessageSent(UUID orderId, long orderNumber, UUID recipientId) {
}

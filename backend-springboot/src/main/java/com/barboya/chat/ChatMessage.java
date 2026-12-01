package com.barboya.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.Instant;
import java.util.UUID;

/** Sin metodos que la cambien: la marca de lectura se escribe con una consulta aparte. */
@Entity
@Table(name = "chat_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {

    @Id
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Long sequence;

    private UUID orderId;
    private UUID senderId;
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    private Party senderParty;

    @Enumerated(EnumType.STRING)
    private Party recipientParty;

    private String body;
    private Instant createdAt;
    private Instant readAt;

    ChatMessage(UUID orderId, UUID senderId, Party senderParty, UUID recipientId, Party recipientParty, String body,
                Instant now) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.senderId = senderId;
        this.senderParty = senderParty;
        this.recipientId = recipientId;
        this.recipientParty = recipientParty;
        this.body = body;
        this.createdAt = now;
    }
}

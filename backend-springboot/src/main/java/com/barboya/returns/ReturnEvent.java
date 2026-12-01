package com.barboya.returns;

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

/** Historial de una devolucion; la base impide cambiarlo. */
@Entity
@Table(name = "order_return_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReturnEvent {

    @Id
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Long sequence;

    private UUID returnId;

    @Enumerated(EnumType.STRING)
    private OrderReturn.Status status;

    private UUID actorId;
    private String note;
    private Instant createdAt;

    ReturnEvent(UUID returnId, OrderReturn.Status status, UUID actorId, String note, Instant now) {
        this.id = UUID.randomUUID();
        this.returnId = returnId;
        this.status = status;
        this.actorId = actorId;
        this.note = note;
        this.createdAt = now;
    }
}

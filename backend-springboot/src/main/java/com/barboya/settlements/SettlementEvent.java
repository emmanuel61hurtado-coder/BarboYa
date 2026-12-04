package com.barboya.settlements;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Historial; la base impide cambiarlo. */
@Entity
@Table(name = "courier_settlement_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SettlementEvent {

    @Id
    private UUID id;
    private UUID settlementId;

    @Enumerated(EnumType.STRING)
    private Settlement.Status status;

    private UUID actorId;
    private String note;
    private Instant createdAt;

    SettlementEvent(UUID settlementId, Settlement.Status status, UUID actorId, String note, Instant now) {
        this.id = UUID.randomUUID();
        this.settlementId = settlementId;
        this.status = status;
        this.actorId = actorId;
        this.note = note;
        this.createdAt = now;
    }
}

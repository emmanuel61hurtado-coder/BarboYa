package com.barboya.settlements;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Lo que un comercio debe devolver a un domiciliario tras una entrega fallida. */
@Entity
@Table(name = "courier_settlements")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Settlement {

    public enum Status {
        PENDING,
        /** El comercio dice que ya devolvio el dinero. */
        PAID,
        CONFIRMED,
        DISPUTED
    }

    public enum Method {
        CASH,
        NEQUI,
        BANK_TRANSFER
    }

    @Id
    private UUID id;
    private UUID orderId;
    private UUID courierId;
    private UUID merchantId;
    private int amountCop;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Enumerated(EnumType.STRING)
    private Method method;

    private String reference;
    private String note;
    @Column(updatable = false)
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private Long version;

    Settlement(UUID orderId, UUID courierId, UUID merchantId, int amountCop, Instant now) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.courierId = courierId;
        this.merchantId = merchantId;
        this.amountCop = amountCop;
        this.status = Status.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void move(Status next, String text, Instant now) {
        status = next;
        note = text;
        updatedAt = now;
    }

    void paidWith(Method how, String proof) {
        method = how;
        reference = proof;
    }
}

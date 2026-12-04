package com.barboya.orders;

import jakarta.persistence.Column;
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

/** Tiempo de servicio efectivo: desde que se toma un pedido hasta que deja de estar a cargo. */
@Entity
@Table(name = "courier_service_periods")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServicePeriod {

    public enum Outcome {
        DELIVERED,
        FAILED,
        CANCELLED,
        RELEASED
    }

    @Id
    private UUID id;
    @Column(updatable = false)
    private UUID courierId;
    @Column(updatable = false)
    private UUID orderId;
    @Column(updatable = false)
    private Instant startedAt;
    private Instant endedAt;
    @Enumerated(EnumType.STRING)
    private Outcome outcome;

    ServicePeriod(UUID courierId, UUID orderId, Instant now) {
        this.id = UUID.randomUUID();
        this.courierId = courierId;
        this.orderId = orderId;
        this.startedAt = now;
    }

    void close(Outcome result, Instant now) {
        endedAt = now;
        outcome = result;
    }
}

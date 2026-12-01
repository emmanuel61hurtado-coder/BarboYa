package com.barboya.returns;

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
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "order_returns")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderReturn {

    public enum Reason {
        /** Derecho de retracto (Ley 1480 de 2011, articulo 47). */
        RETRACT,
        DEFECTIVE,
        WRONG_ITEM,
        MISSING_ITEM
    }

    public enum Status {
        REQUESTED,
        /** El comercio acepto y debe devolver el dinero. */
        ACCEPTED,
        REJECTED,
        /** El comercio dice que ya devolvio el dinero; falta que el cliente confirme. */
        REFUNDED,
        CONFIRMED,
        /** El cliente dice que no recibio el dinero: lo revisa Soporte. */
        DISPUTED,
        CANCELLED
    }

    public enum Method {
        CASH,
        NEQUI,
        BANK_TRANSFER
    }

    /** Las que esperan que alguien haga algo. */
    public static final Set<Status> OPEN = EnumSet.of(Status.REQUESTED, Status.ACCEPTED, Status.REFUNDED);

    @Id
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Long number;

    private UUID orderId;
    private UUID customerId;
    private UUID merchantId;

    @Enumerated(EnumType.STRING)
    private Reason reason;

    private String detail;

    @Enumerated(EnumType.STRING)
    private Status status;

    private int amountCop;
    private int itemsCop;
    private String response;

    @Enumerated(EnumType.STRING)
    private Method refundMethod;

    private String refundReference;
    private Instant respondDueAt;
    private Instant refundDueAt;

    @Column(updatable = false)
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private Long version;

    OrderReturn(UUID orderId, UUID customerId, UUID merchantId, Reason reason, String detail, int amountCop,
                int itemsCop, Instant respondDueAt, Instant refundDueAt, Instant now) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.customerId = customerId;
        this.merchantId = merchantId;
        this.reason = reason;
        this.detail = detail;
        this.status = Status.REQUESTED;
        this.amountCop = amountCop;
        this.itemsCop = itemsCop;
        this.respondDueAt = respondDueAt;
        this.refundDueAt = refundDueAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void move(Status next, Instant now) {
        status = next;
        updatedAt = now;
    }

    void answer(String text) {
        response = text;
    }

    void refunded(Method method, String reference) {
        refundMethod = method;
        refundReference = reference;
    }
}

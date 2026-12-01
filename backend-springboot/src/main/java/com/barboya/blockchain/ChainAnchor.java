package com.barboya.blockchain;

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
import java.util.UUID;

@Entity
@Table(name = "chain_anchors")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChainAnchor {

    public static final int MAX_ATTEMPTS = 5;

    public enum Kind {
        ORDER_DELIVERED,
        RATING,
        RATING_VISIBILITY
    }

    public enum Status {
        PENDING,
        SENT,
        CONFIRMED,
        FAILED
    }

    @Id
    private UUID id;

    @Generated(event = EventType.INSERT)
    @Column(insertable = false, updatable = false)
    private Long sequence;

    @Enumerated(EnumType.STRING)
    private Kind kind;

    private UUID subjectId;
    private String refHash;
    private String dataHash;
    private Integer stars;
    private Boolean counted;

    @Enumerated(EnumType.STRING)
    private Status status;

    private String txHash;
    private int attempts;
    private String lastError;

    @Column(updatable = false)
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private Long version;

    ChainAnchor(Kind kind, UUID subjectId, String refHash, String dataHash, Integer stars, Boolean counted,
                Instant now) {
        this.id = UUID.randomUUID();
        this.kind = kind;
        this.subjectId = subjectId;
        this.refHash = refHash;
        this.dataHash = dataHash;
        this.stars = stars;
        this.counted = counted;
        this.status = Status.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    void sent(String transaction, Instant now) {
        status = Status.SENT;
        txHash = transaction;
        updatedAt = now;
    }

    void confirmed(Instant now) {
        status = Status.CONFIRMED;
        lastError = null;
        updatedAt = now;
    }

    /** Se reintenta hasta el limite; despues espera a una persona. */
    void failed(String error, Instant now) {
        attempts++;
        status = attempts >= MAX_ATTEMPTS ? Status.FAILED : Status.PENDING;
        lastError = error == null || error.length() <= 300 ? error : error.substring(0, 300);
        updatedAt = now;
    }

    void retry(Instant now) {
        attempts = 0;
        status = Status.PENDING;
        updatedAt = now;
    }
}

package com.barboya.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/** Codigo de respaldo: sirve una vez y solo se guarda su huella. */
@Entity
@Table(name = "mfa_recovery_codes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecoveryCode {

    @Id
    private UUID id;
    private UUID userId;
    private String codeHash;
    private Instant usedAt;
    @Column(updatable = false)
    private Instant createdAt;

    RecoveryCode(UUID userId, String codeHash, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.codeHash = codeHash;
        this.createdAt = now;
    }

    void use(Instant now) {
        usedAt = now;
    }
}

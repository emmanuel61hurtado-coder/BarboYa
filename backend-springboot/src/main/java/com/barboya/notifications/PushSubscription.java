package com.barboya.notifications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "push_subscriptions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PushSubscription {

    @Id
    private UUID id;
    private UUID userId;
    private UUID sessionId;
    private String endpoint;
    private String p256dh;
    private String auth;
    @Column(updatable = false)
    private Instant createdAt;

    PushSubscription(String endpoint, Instant now) {
        this.id = UUID.randomUUID();
        this.endpoint = endpoint;
        this.createdAt = now;
    }

    /** El mismo navegador pasa a quien inicio sesion en el. */
    void assign(UUID owner, UUID session, String key, String secret) {
        userId = owner;
        sessionId = session;
        p256dh = key;
        auth = secret;
    }
}

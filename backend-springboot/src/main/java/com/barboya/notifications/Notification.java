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
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

    @Id
    private UUID id;
    private UUID userId;
    private String title;
    private String body;
    private String url;
    private String tag;
    @Column(updatable = false)
    private Instant createdAt;
    private Instant readAt;

    Notification(UUID userId, String title, String body, String url, String tag, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.title = title;
        this.body = body;
        this.url = url;
        this.tag = tag;
        this.createdAt = now;
    }
}

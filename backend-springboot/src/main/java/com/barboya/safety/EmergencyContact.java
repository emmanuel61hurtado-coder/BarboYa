package com.barboya.safety;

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
@Table(name = "emergency_contacts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmergencyContact {

    @Id
    private UUID id;
    private UUID userId;
    private String name;
    private String phone;
    private String email;
    @Column(updatable = false)
    private Instant createdAt;

    EmergencyContact(UUID userId, String name, String phone, String email, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.name = name;
        this.phone = phone;
        this.email = email;
        this.createdAt = now;
    }
}

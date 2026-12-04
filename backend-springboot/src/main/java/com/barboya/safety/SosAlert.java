package com.barboya.safety;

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

@Entity
@Table(name = "sos_alerts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SosAlert {

    public enum Status {
        ACTIVE,
        /** La persona dijo que esta a salvo. */
        SAFE,
        /** Un contacto o el equipo indico que ya fue atendida. */
        ATTENDED,
        /** Se cerro sola por llevar demasiado tiempo abierta. */
        EXPIRED
    }

    public enum EndedBy {
        USER,
        CONTACT,
        STAFF,
        SYSTEM
    }

    @Id
    private UUID id;
    private UUID userId;

    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(updatable = false)
    private Instant startedAt;
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    private EndedBy endedBy;

    private String closingNote;
    private Double latitude;
    private Double longitude;
    @Column(name = "accuracy_m")
    private Integer accuracyM;
    private Instant locatedAt;
    private Instant acknowledgedAt;

    @Version
    private Long version;

    SosAlert(UUID userId, Instant now) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.status = Status.ACTIVE;
        this.startedAt = now;
    }

    void locate(double lat, double lng, Integer accuracy, Instant now) {
        latitude = lat;
        longitude = lng;
        accuracyM = accuracy;
        locatedAt = now;
    }

    void acknowledge(Instant now) {
        acknowledgedAt = now;
    }

    void end(Status result, EndedBy by, String note, Instant now) {
        status = result;
        endedBy = by;
        closingNote = note;
        endedAt = now;
    }

    void forgetLocation() {
        latitude = null;
        longitude = null;
        accuracyM = null;
        locatedAt = null;
    }
}

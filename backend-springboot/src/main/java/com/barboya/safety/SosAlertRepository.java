package com.barboya.safety;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SosAlertRepository extends JpaRepository<SosAlert, UUID> {

    Optional<SosAlert> findByUserIdAndStatus(UUID userId, SosAlert.Status status);

    Optional<SosAlert> findFirstByUserIdOrderByStartedAtDesc(UUID userId);

    List<SosAlert> findByStatusOrderByStartedAt(SosAlert.Status status);

    List<SosAlert> findByStatusAndStartedAtBefore(SosAlert.Status status, Instant limit);

    long countByStatus(SosAlert.Status status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from SosAlert a where a.id = :id")
    Optional<SosAlert> lockById(@Param("id") UUID id);

    /** Las posiciones de alertas cerradas no se conservan indefinidamente. */
    @Modifying
    @Query("update SosAlert a set a.latitude = null, a.longitude = null, a.accuracyM = null, a.locatedAt = null "
            + "where a.endedAt < :limit and a.latitude is not null")
    int forgetLocationsEndedBefore(@Param("limit") Instant limit);

    @Modifying
    @Query("update SosAlert a set a.latitude = null, a.longitude = null, a.accuracyM = null, a.locatedAt = null "
            + "where a.userId = :userId")
    void forgetLocationsOf(@Param("userId") UUID userId);
}

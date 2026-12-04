package com.barboya.orders;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServicePeriodRepository extends JpaRepository<ServicePeriod, UUID> {

    Optional<ServicePeriod> findByOrderIdAndEndedAtIsNull(UUID orderId);

    List<ServicePeriod> findByCourierIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndEndedAtNotNull(
            UUID courierId, Instant from, Instant to);

    List<ServicePeriod> findByStartedAtGreaterThanEqualAndStartedAtLessThanAndEndedAtNotNull(
            Instant from, Instant to);
}

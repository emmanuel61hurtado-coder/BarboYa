package com.barboya.returns;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderReturnRepository extends JpaRepository<OrderReturn, UUID> {

    List<OrderReturn> findByOrderIdOrderByCreatedAt(UUID orderId);

    Page<OrderReturn> findByMerchantIdAndStatusIn(
            UUID merchantId, Collection<OrderReturn.Status> statuses, Pageable pageable);

    @Query("select coalesce(sum(r.amountCop), 0) from OrderReturn r "
            + "where r.status = com.barboya.returns.OrderReturn.Status.CONFIRMED "
            + "and r.updatedAt >= :from and r.updatedAt < :to")
    long confirmedTotal(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(r.amountCop), 0) from OrderReturn r "
            + "where r.status = com.barboya.returns.OrderReturn.Status.CONFIRMED "
            + "and r.merchantId = :merchant and r.updatedAt >= :from and r.updatedAt < :to")
    long confirmedTotal(@Param("merchant") UUID merchantId, @Param("from") Instant from, @Param("to") Instant to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from OrderReturn r where r.id = :id")
    Optional<OrderReturn> lockById(@Param("id") UUID id);
}

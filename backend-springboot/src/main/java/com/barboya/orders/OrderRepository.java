package com.barboya.orders;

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

public interface OrderRepository extends JpaRepository<CustomerOrder, UUID> {

    Optional<CustomerOrder> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    Page<CustomerOrder> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    Page<CustomerOrder> findByBusinessIdAndStatusInOrderByCreatedAtDesc(
            UUID businessId, Collection<OrderStatus> statuses, Pageable pageable);

    List<CustomerOrder> findByFulfillmentAndCourierIdIsNullAndStatusIn(
            CustomerOrder.Fulfillment fulfillment, Collection<OrderStatus> statuses);

    Optional<CustomerOrder> findFirstByCourierIdAndStatusIn(UUID courierId, Collection<OrderStatus> statuses);

    Page<CustomerOrder> findByCourierIdAndStatusInOrderByCreatedAtDesc(
            UUID courierId, Collection<OrderStatus> statuses, Pageable pageable);

    @Query("""
            select coalesce(sum(o.deliveryFeeCop - o.courierCommissionCop), 0) from CustomerOrder o
            where o.courierId = :courierId and o.status = com.barboya.orders.OrderStatus.DELIVERED
              and o.deliveredAt >= :since""")
    long earningsSince(@Param("courierId") UUID courierId, @Param("since") Instant since);

    /** Pedidos sin respuesta cuyo plazo ya paso. */
    @Query("select o.id from CustomerOrder o where o.status = :status and (o.respondBy < :now "
            + "or (o.respondBy is null and o.createdAt < :cutoff)) order by o.createdAt")
    List<UUID> findIdsDueBefore(@Param("status") OrderStatus status, @Param("now") Instant now,
                                @Param("cutoff") Instant cutoff, Pageable pageable);

    List<CustomerOrder> findByBusinessIdAndStatusAndDeliveredAtGreaterThanEqualAndDeliveredAtLessThan(
            UUID businessId, OrderStatus status, Instant from, Instant to);

    List<CustomerOrder> findByBusinessIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            UUID businessId, Instant from, Instant to);

    List<CustomerOrder> findByStatusAndDeliveredAtGreaterThanEqualAndDeliveredAtLessThan(
            OrderStatus status, Instant from, Instant to);

    List<CustomerOrder> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);

    @Query("select count(o) from CustomerOrder o where o.status in :statuses and (o.customerId = :user "
            + "or o.courierId = :user or o.businessId in (select b.id from Business b where b.ownerId = :user))")
    long countParticipating(@Param("user") UUID userId, @Param("statuses") Collection<OrderStatus> statuses);

    /** Pedidos para ya que esperan domiciliario. */
    long countByFulfillmentAndCourierIdIsNullAndScheduledForIsNullAndStatusIn(
            CustomerOrder.Fulfillment fulfillment, Collection<OrderStatus> statuses);

    long countByCourierIdIsNotNullAndStatusIn(Collection<OrderStatus> statuses);

    Page<CustomerOrder> findByNumber(Long number, Pageable pageable);

    Page<CustomerOrder> findByStatusIn(Collection<OrderStatus> statuses, Pageable pageable);

    /** Bloqueado: dos acciones simultaneas sobre un pedido se aplican en orden. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CustomerOrder o where o.id = :id")
    Optional<CustomerOrder> lockById(@Param("id") UUID id);
}

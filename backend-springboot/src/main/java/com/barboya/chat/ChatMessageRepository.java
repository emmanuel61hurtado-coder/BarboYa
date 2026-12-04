package com.barboya.chat;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {

    List<ChatMessage> findByOrderIdOrderBySequence(UUID orderId);

    long countByOrderIdAndSenderIdAndCreatedAtAfter(UUID orderId, UUID senderId, Instant since);

    /** Pedidos con mensajes sin leer para esa persona. */
    interface Unread {
        UUID getOrderId();

        long getCount();
    }

    @Query("""
            select m.orderId as orderId, count(m) as count from ChatMessage m
            where m.recipientId = :userId and m.readAt is null
              and (m.senderParty <> :courier or exists (
                  select o.id from CustomerOrder o where o.id = m.orderId and o.courierId = m.senderId))
            group by m.orderId""")
    List<Unread> unread(@Param("userId") UUID userId, @Param("courier") Party courier);

    @Modifying
    @Query(value = """
            update chat_messages set read_at = :now
            where order_id = :orderId and recipient_id = :userId and sender_party = :from and read_at is null""",
            nativeQuery = true)
    void markRead(@Param("orderId") UUID orderId, @Param("userId") UUID userId, @Param("from") String from,
                  @Param("now") Instant now);
}

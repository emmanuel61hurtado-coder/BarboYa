package com.barboya.chat;

import com.barboya.audit.AuditAction;
import com.barboya.audit.AuditService;
import com.barboya.chat.ChatDtos.Conversation;
import com.barboya.chat.ChatDtos.Message;
import com.barboya.chat.ChatDtos.NewMessage;
import com.barboya.chat.ChatDtos.Transcript;
import com.barboya.chat.ChatDtos.UnreadOrder;
import com.barboya.common.ApiException;
import com.barboya.common.ClientInfo;
import com.barboya.orders.OrderAccess;
import com.barboya.users.User;
import com.barboya.users.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Conversaciones de a dos dentro de un pedido: cliente, comercio y domiciliario.
 * Cada quien ve solo lo que envio o recibio.
 */
@Service
@Transactional
public class ChatService {

    /** Margen despues de entregar, para avisar de un olvido; luego queda Soporte. */
    static final Duration AFTER_DELIVERY = Duration.ofHours(2);
    static final int MAX_PER_WINDOW = 20;
    static final Duration WINDOW = Duration.ofMinutes(5);

    private final ChatMessageRepository messages;
    private final OrderAccess orders;
    private final UserRepository users;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ChatService(ChatMessageRepository messages, OrderAccess orders, UserRepository users, AuditService audit,
                       ApplicationEventPublisher events, Clock clock) {
        this.messages = messages;
        this.orders = orders;
        this.users = users;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Conversation> conversations(UUID userId, UUID orderId) {
        OrderAccess.Room room = room(orderId);
        Party me = partyOf(room, userId);
        List<ChatMessage> mine = messages.findByOrderIdOrderBySequence(orderId).stream()
                .filter(m -> m.getSenderId().equals(userId) || m.getRecipientId().equals(userId))
                .toList();
        boolean open = open(room);
        List<Conversation> result = new ArrayList<>();
        members(room).forEach((party, id) -> {
            if (party == me) {
                return;
            }
            // Con esta persona: lo hablado con un domiciliario anterior no aparece
            List<ChatMessage> thread = mine.stream()
                    .filter(m -> m.getSenderId().equals(id) || m.getRecipientId().equals(id))
                    .toList();
            long unread = thread.stream()
                    .filter(m -> m.getRecipientId().equals(userId) && m.getReadAt() == null).count();
            result.add(new Conversation(party, name(room, party, id), open, unread, thread.stream()
                    .map(m -> new Message(m.getId(), m.getSenderId().equals(userId), m.getBody(), m.getCreatedAt()))
                    .toList()));
        });
        return result;
    }

    public Message send(UUID userId, UUID orderId, NewMessage request) {
        OrderAccess.Room room = room(orderId);
        Party me = partyOf(room, userId);
        UUID recipient = members(room).get(request.to());
        if (recipient == null || request.to() == me) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_RECIPIENT", "No hay a quien escribir en este pedido");
        }
        if (!open(room)) {
            throw new ApiException(HttpStatus.CONFLICT, "CHAT_CLOSED",
                    "El chat de este pedido ya cerro. Si necesitas ayuda, abre un caso en Soporte");
        }
        Instant now = clock.instant();
        // Se bloquea la cuenta para que el limite valga tambien con envios simultaneos
        users.lockById(userId);
        if (messages.countByOrderIdAndSenderIdAndCreatedAtAfter(orderId, userId, now.minus(WINDOW))
                >= MAX_PER_WINDOW) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_MESSAGES",
                    "Enviaste muchos mensajes seguidos; espera unos minutos");
        }
        ChatMessage saved = messages.save(new ChatMessage(orderId, userId, me, recipient, request.to(),
                request.body().trim(), now));
        events.publishEvent(new ChatMessageSent(orderId, room.number(), recipient));
        return new Message(saved.getId(), true, saved.getBody(), saved.getCreatedAt());
    }

    public void markRead(UUID userId, UUID orderId, Party from) {
        partyOf(room(orderId), userId);
        messages.markRead(orderId, userId, from.name(), clock.instant());
    }

    @Transactional(readOnly = true)
    public List<UnreadOrder> unread(UUID userId) {
        return messages.unread(userId, Party.COURIER).stream()
                .map(u -> new UnreadOrder(u.getOrderId(), u.getCount())).toList();
    }

    /** Para resolver un reclamo. Cada consulta queda en la auditoria. */
    public List<Transcript> review(UUID staffId, UUID orderId, ClientInfo client) {
        OrderAccess.Room room = room(orderId);
        audit.record(AuditAction.CHAT_VIEWED, staffId, room.customerId(), "pedido " + room.number(), client);
        List<ChatMessage> all = messages.findByOrderIdOrderBySequence(orderId);
        Map<UUID, String> people = users.findAllById(all.stream().map(ChatMessage::getSenderId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, User::getFullName));
        return all.stream()
                .map(m -> new Transcript(m.getSenderParty(), people.get(m.getSenderId()), m.getRecipientParty(),
                        m.getBody(), m.getCreatedAt()))
                .toList();
    }

    private OrderAccess.Room room(UUID orderId) {
        return orders.room(orderId).orElseThrow(ChatService::notFound);
    }

    private static Party partyOf(OrderAccess.Room room, UUID userId) {
        return members(room).entrySet().stream()
                .filter(e -> e.getValue().equals(userId))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow(ChatService::notFound);
    }

    private static Map<Party, UUID> members(OrderAccess.Room room) {
        Map<Party, UUID> members = new EnumMap<>(Party.class);
        members.put(Party.CUSTOMER, room.customerId());
        members.put(Party.BUSINESS, room.merchantId());
        if (room.courierId() != null) {
            members.put(Party.COURIER, room.courierId());
        }
        return members;
    }

    private String name(OrderAccess.Room room, Party party, UUID id) {
        return party == Party.BUSINESS ? room.businessName()
                : users.findById(id).map(User::getFullName).orElse("Cuenta eliminada");
    }

    private boolean open(OrderAccess.Room room) {
        return room.active() || room.deliveredAt() != null
                && clock.instant().isBefore(room.deliveredAt().plus(AFTER_DELIVERY));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Pedido no encontrado");
    }
}

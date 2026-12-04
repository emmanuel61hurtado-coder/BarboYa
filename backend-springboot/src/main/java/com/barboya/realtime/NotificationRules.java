package com.barboya.realtime;

import com.barboya.chat.ChatMessageSent;
import com.barboya.couriers.CourierPresence;
import com.barboya.couriers.CourierPresenceRepository;
import com.barboya.notifications.NotificationCreated;
import com.barboya.notifications.NotificationService;
import com.barboya.orders.CourierAssigned;
import com.barboya.orders.CourierStanding;
import com.barboya.settlements.SettlementChanged;
import com.barboya.orders.OrderAccess;
import com.barboya.orders.OrderStatusChanged;
import com.barboya.returns.ReturnChanged;
import com.barboya.support.TicketChanged;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Quien debe enterarse de que. Los textos no llevan nombres, direcciones ni lo
 * que se escribio: pueden verse en una pantalla bloqueada.
 */
@Component
class NotificationRules {

    private final NotificationService notifications;
    private final CourierPresenceRepository presence;
    private final OrderAccess orders;
    private final EventsSocketHandler socket;

    private final CourierStanding standing;

    NotificationRules(NotificationService notifications, CourierPresenceRepository presence, OrderAccess orders,
                      EventsSocketHandler socket, CourierStanding standing) {
        this.standing = standing;
        this.notifications = notifications;
        this.presence = presence;
        this.orders = orders;
        this.socket = socket;
    }

    @EventListener
    public void orderChanged(OrderStatusChanged e) {
        String title = "Pedido #" + e.number();
        String customer = switch (e.status()) {
            case PLACED -> null;
            case PREPARING -> "El comercio aceptó tu pedido.";
            case READY -> e.pickup() ? "Ya puedes recoger tu pedido." : "Tu pedido está listo para salir.";
            case OUT_FOR_DELIVERY -> "Tu pedido va en camino.";
            case DELIVERED -> "Pedido entregado. Puedes calificarlo.";
            case REJECTED -> "El comercio no pudo aceptar tu pedido.";
            case CANCELLED -> "El pedido fue cancelado.";
            case FAILED -> "No se pudo entregar el pedido.";
        };
        String merchant = switch (e.status()) {
            case PLACED -> "Tienes un pedido nuevo.";
            case OUT_FOR_DELIVERY -> "El pedido salió para entrega.";
            case DELIVERED -> "El pedido fue entregado.";
            case CANCELLED -> "El pedido fue cancelado.";
            case FAILED -> "No se pudo entregar el pedido.";
            default -> null;
        };
        String courier = switch (e.status()) {
            case READY -> "El pedido está listo para recoger.";
            case CANCELLED -> "El pedido fue cancelado.";
            default -> null;
        };
        // Nadie recibe aviso de lo que acaba de hacer
        tell(e.customerId(), e.actorId(), title, customer, "/pedidos/" + e.orderId(), "order-" + e.orderId());
        tell(e.merchantId(), e.actorId(), title, merchant, "/recibidos", "order-" + e.orderId());
        tell(e.courierId(), e.actorId(), title, courier, "/entregas", "order-" + e.orderId());
        if (e.offeredToCouriers()) {
            presence.findByOnlineTrue().stream().map(CourierPresence::getCourierId)
                    // Quien aun no puede verlo no recibe el aviso
                    .filter(standing::seesOffersFirst)
                    .forEach(id -> tell(id, e.actorId(), "Hay un pedido disponible",
                            "Abre Entregas para ver si te sirve.", "/entregas", "offers"));
        }
    }

    @EventListener
    public void courierAssigned(CourierAssigned e) {
        String title = "Pedido #" + e.number();
        tell(e.customerId(), null, title, "Un domiciliario tomó tu pedido.", "/pedidos/" + e.orderId(),
                "order-" + e.orderId());
        tell(e.merchantId(), null, title, "Un domiciliario tomó el pedido.", "/recibidos",
                "order-" + e.orderId());
    }

    @EventListener
    public void settlementChanged(SettlementChanged e) {
        String title = "Pedido #" + e.orderNumber();
        String courier = switch (e.status()) {
            case PENDING -> "El comercio debe devolverte lo que pagaste por ese pedido.";
            case PAID -> "El comercio registró la devolución del dinero. Confirma si lo recibiste.";
            default -> null;
        };
        String merchant = switch (e.status()) {
            case PENDING -> "Debes devolver al domiciliario lo que pagó por el pedido no entregado.";
            case CONFIRMED -> "El domiciliario confirmó que recibió el dinero.";
            case DISPUTED -> "El domiciliario dice que no ha recibido el dinero.";
            default -> null;
        };
        tell(e.courierId(), e.actorId(), title, courier, "/reintegros", "settlement-" + e.orderId());
        tell(e.merchantId(), e.actorId(), title, merchant, "/reintegros", "settlement-" + e.orderId());
    }

    @EventListener
    public void returnChanged(ReturnChanged e) {
        String customer = switch (e.status()) {
            case ACCEPTED -> "El comercio aceptó tu devolución.";
            case REJECTED -> "El comercio no aceptó tu devolución.";
            case REFUNDED -> "El comercio registró el reintegro. Confirma si lo recibiste.";
            default -> null;
        };
        String merchant = switch (e.status()) {
            case REQUESTED -> "Un cliente pidió una devolución.";
            case CANCELLED -> "El cliente retiró la devolución.";
            case CONFIRMED -> "El cliente confirmó el reintegro.";
            case DISPUTED -> "El cliente dice que no recibió el reintegro.";
            default -> null;
        };
        String title = "Pedido #" + e.orderNumber();
        tell(e.customerId(), e.actorId(), title, customer, "/pedidos/" + e.orderId(), "return-" + e.orderId());
        tell(e.merchantId(), e.actorId(), title, merchant, "/devoluciones", "return-" + e.orderId());
    }

    @EventListener
    public void chatMessage(ChatMessageSent e) {
        String url = orders.room(e.orderId())
                .map(room -> e.recipientId().equals(room.customerId()) ? "/pedidos/" + e.orderId()
                        : e.recipientId().equals(room.merchantId()) ? "/recibidos" : "/entregas")
                .orElse("/");
        notifications.add(e.recipientId(), "Pedido #" + e.orderNumber(), "Tienes un mensaje nuevo.", url,
                "chat-" + e.orderId());
    }

    @EventListener
    public void ticketAnswered(TicketChanged e) {
        notifications.add(e.openerId(), "Soporte", "Hay novedades en tu caso.", "/soporte/" + e.ticketId(),
                "ticket-" + e.ticketId());
    }

    /** La campana de la aplicacion se actualiza sola. */
    @Async
    @TransactionalEventListener
    public void refreshInbox(NotificationCreated e) {
        socket.sendTo(Set.of(e.userId()), Map.of("type", "notifications.updated"));
    }

    private void tell(UUID userId, UUID actorId, String title, String body, String url, String tag) {
        if (userId != null && body != null && !Objects.equals(userId, actorId)) {
            notifications.add(userId, title, body, url, tag);
        }
    }
}

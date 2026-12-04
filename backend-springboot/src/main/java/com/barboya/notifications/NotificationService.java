package com.barboya.notifications;

import com.barboya.common.ApiException;
import com.barboya.config.PushProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class NotificationService {

    public record Item(UUID id, String title, String body, String url, Instant at, boolean read) {
    }

    public record Inbox(long unread, List<Item> items) {
    }

    static final Duration RETENTION = Duration.ofDays(30);
    private static final int MAX_DEVICES = 5;
    /** Servicios de avisos de los navegadores; el servidor no llama a ninguna otra direccion. */
    private static final List<String> PUSH_HOSTS = List.of(
            "fcm.googleapis.com", ".push.services.mozilla.com", ".push.apple.com", ".notify.windows.com");

    private final NotificationRepository notifications;
    private final PushSubscriptionRepository subscriptions;
    private final PushProperties settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, PushSubscriptionRepository subscriptions,
                               PushProperties settings, ApplicationEventPublisher events, Clock clock) {
        this.notifications = notifications;
        this.subscriptions = subscriptions;
        this.settings = settings;
        this.events = events;
        this.clock = clock;
    }

    /** Se guarda en la transaccion del hecho y se envia al dispositivo despues de confirmarla. */
    public void add(UUID userId, String title, String body, String url, String tag) {
        notifications.replaceUnread(userId, tag);
        notifications.save(new Notification(userId, title, body, url, tag, clock.instant()));
        events.publishEvent(new NotificationCreated(userId, title, body, url, tag));
    }

    @Transactional(readOnly = true)
    public Inbox inbox(UUID userId) {
        return new Inbox(notifications.countByUserIdAndReadAtIsNull(userId),
                notifications.findTop30ByUserIdOrderByCreatedAtDesc(userId).stream()
                        .map(n -> new Item(n.getId(), n.getTitle(), n.getBody(), n.getUrl(), n.getCreatedAt(),
                                n.getReadAt() != null))
                        .toList());
    }

    public void markAllRead(UUID userId) {
        notifications.markAllRead(userId, clock.instant());
    }

    public void subscribe(UUID userId, UUID sessionId, String endpoint, String p256dh, String auth) {
        if (!settings.enabled()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PUSH_UNAVAILABLE",
                    "Los avisos al dispositivo no estan configurados");
        }
        if (!isPushService(endpoint) || !validKeys(p256dh, auth)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SUBSCRIPTION",
                    "Este navegador envio una suscripcion que no se puede usar");
        }
        PushSubscription subscription = subscriptions.findByEndpoint(endpoint)
                .orElseGet(() -> new PushSubscription(endpoint, clock.instant()));
        subscription.assign(userId, sessionId, p256dh, auth);
        subscriptions.saveAndFlush(subscription);
        // Se conservan los dispositivos mas recientes
        List<PushSubscription> own = subscriptions.findByUserIdOrderByCreatedAt(userId);
        own.stream().limit(Math.max(0, own.size() - MAX_DEVICES)).forEach(subscriptions::delete);
    }

    public void unsubscribe(UUID userId, String endpoint) {
        subscriptions.findByEndpoint(endpoint)
                .filter(s -> s.getUserId().equals(userId))
                .ifPresent(subscriptions::delete);
    }

    /** Al eliminar la cuenta. */
    public void forget(UUID userId) {
        notifications.deleteByUser(userId);
        subscriptions.deleteByUser(userId);
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "America/Bogota")
    public void purge() {
        notifications.deleteOlderThan(clock.instant().minus(RETENTION));
    }

    static boolean isPushService(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && PUSH_HOSTS.stream().anyMatch(allowed -> allowed.startsWith(".")
                            ? host.endsWith(allowed) : host.equals(allowed));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean validKeys(String p256dh, String auth) {
        try {
            WebPushCrypto.publicKey(WebPushCrypto.decode(p256dh));
            return WebPushCrypto.decode(auth).length == 16;
        } catch (Exception ex) {
            return false;
        }
    }
}

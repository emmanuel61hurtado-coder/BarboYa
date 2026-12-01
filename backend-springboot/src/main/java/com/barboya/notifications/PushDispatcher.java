package com.barboya.notifications;

import com.barboya.auth.AuthSessionRepository;
import com.barboya.config.PushProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Envia cada aviso a los dispositivos con sesion abierta, sin retrasar la operacion. */
@Component
class PushDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

    /**
     * Hilos propios: un servicio de avisos lento no retrasa el correo ni los cambios en
     * vivo. Si se acumulan demasiados se descartan; siguen en la bandeja de la app.
     */
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(500), Thread.ofPlatform().name("push-", 0).daemon(true).factory(),
            (task, executor) -> log.warn("Demasiados avisos pendientes: se descarta uno"));

    private final PushSubscriptionRepository subscriptions;
    private final AuthSessionRepository sessions;
    private final PushTransport transport;
    private final PushProperties settings;
    private final ObjectMapper json;
    private final Clock clock;

    PushDispatcher(PushSubscriptionRepository subscriptions, AuthSessionRepository sessions, PushTransport transport,
                   PushProperties settings, ObjectMapper json, Clock clock) {
        this.subscriptions = subscriptions;
        this.sessions = sessions;
        this.transport = transport;
        this.settings = settings;
        this.json = json;
        this.clock = clock;
    }

    @TransactionalEventListener
    public void queue(NotificationCreated event) {
        if (settings.enabled()) {
            sender.execute(() -> send(event));
        }
    }

    @PreDestroy
    void shutdown() {
        sender.shutdown();
    }

    private void send(NotificationCreated event) {
        byte[] message;
        try {
            message = json.writeValueAsBytes(Map.of("title", event.title(), "body", event.body(),
                    "url", event.url(), "tag", event.tag()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
        for (PushSubscription subscription : subscriptions.findByUserIdOrderByCreatedAt(event.userId())) {
            boolean signedIn = sessions.findById(subscription.getSessionId())
                    .filter(s -> s.isActive(clock.instant())).isPresent();
            if (!signedIn) {
                subscriptions.delete(subscription);
                continue;
            }
            try {
                int status = transport.send(subscription, message);
                if (status == 404 || status == 410) {
                    subscriptions.delete(subscription);
                } else if (status >= 300) {
                    log.warn("El servicio de avisos respondio {}", status);
                }
            } catch (IOException ex) {
                // El aviso queda en la aplicacion; no se registra la direccion del dispositivo
                log.warn("No se pudo enviar un aviso: {}", ex.getClass().getSimpleName());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}

package com.barboya.blockchain;

import com.barboya.common.ApiException;
import com.barboya.config.BlockchainProperties;
import com.barboya.orders.OrderDelivered;
import com.barboya.ratings.RatingPublished;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Anota en la misma transaccion del negocio lo que debe quedar en la cadena y lo
 * envia despues, de uno en uno. Si la cadena no responde, nada se pierde ni se
 * detiene la operacion.
 */
@Service
public class ChainService {

    public record Anchor(
            UUID id, ChainAnchor.Kind kind, UUID subjectId, ChainAnchor.Status status, String txHash, int attempts,
            String lastError, Instant createdAt) {

        static Anchor from(ChainAnchor a) {
            return new Anchor(a.getId(), a.getKind(), a.getSubjectId(), a.getStatus(), a.getTxHash(),
                    a.getAttempts(), a.getLastError(), a.getCreatedAt());
        }
    }

    public record Overview(
            boolean enabled, long pending, long sent, long confirmed, long failed, List<Anchor> recent) {
    }

    static final Duration MAX_WAIT = Duration.ofMinutes(10);

    private final ChainAnchorRepository anchors;
    private final BlockchainProperties settings;
    private final ObjectProvider<ChainGateway> gateway;
    private final Clock clock;
    private final ChainHashes hashes;

    ChainService(ChainAnchorRepository anchors, BlockchainProperties settings, ObjectProvider<ChainGateway> gateway,
                 Clock clock) {
        this.anchors = anchors;
        this.settings = settings;
        this.gateway = gateway;
        this.clock = clock;
        this.hashes = new ChainHashes(settings.salt());
    }

    @EventListener
    @Transactional
    public void onDelivered(OrderDelivered event) {
        if (settings.enabled()) {
            anchors.save(new ChainAnchor(ChainAnchor.Kind.ORDER_DELIVERED, event.orderId(),
                    hashes.order(event.orderId()),
                    hashes.delivery(event.orderId(), event.totalCop(), event.deliveredAt()), null, null,
                    clock.instant()));
        }
    }

    @EventListener
    @Transactional
    public void onRating(RatingPublished event) {
        if (!settings.enabled()) {
            return;
        }
        String rating = hashes.rating(event.ratingId());
        if (event.created()) {
            anchors.save(new ChainAnchor(ChainAnchor.Kind.RATING, event.ratingId(), rating,
                    hashes.subject(event.target().name(), event.targetId()), event.stars(), null, clock.instant()));
        } else if (anchors.findBySubjectIdOrderBySequence(event.ratingId()).stream()
                .anyMatch(a -> a.getKind() == ChainAnchor.Kind.RATING)) {
            // Solo se cambia la visibilidad de lo que se llego a anotar
            anchors.save(new ChainAnchor(ChainAnchor.Kind.RATING_VISIBILITY, event.ratingId(), rating, null, null,
                    event.counted(), clock.instant()));
        }
    }

    /**
     * Avanza el primero de la cola: lo envia o consulta su resultado.
     *
     * @return si hubo avance y conviene seguir
     */
    @Transactional
    public boolean processNext() {
        ChainGateway chain = gateway.getIfAvailable();
        var next = anchors.findFirstByStatusInOrderBySequence(
                Set.of(ChainAnchor.Status.PENDING, ChainAnchor.Status.SENT));
        if (chain == null || next.isEmpty()) {
            return false;
        }
        ChainAnchor anchor = next.get();
        try {
            if (anchor.getStatus() == ChainAnchor.Status.PENDING) {
                if (anchor.getAttempts() > 0 && chain.alreadyRecorded(anchor)) {
                    anchor.confirmed(clock.instant());
                } else {
                    anchor.sent(chain.send(anchor), clock.instant());
                }
                return true;
            }
            var result = chain.result(anchor.getTxHash());
            if (result.isEmpty()) {
                // Una transaccion que nunca entra en un bloque no puede detener la cola
                if (anchor.getUpdatedAt().isBefore(clock.instant().minus(MAX_WAIT))) {
                    anchor.failed("La transaccion no se confirmo a tiempo", clock.instant());
                }
                return false;
            }
            if (result.get()) {
                anchor.confirmed(clock.instant());
            } else {
                anchor.failed("La cadena rechazo la transaccion", clock.instant());
            }
            return true;
        } catch (Exception ex) {
            anchor.failed(ex.getMessage(), clock.instant());
            return false;
        }
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        return new Overview(settings.enabled(), anchors.countByStatus(ChainAnchor.Status.PENDING),
                anchors.countByStatus(ChainAnchor.Status.SENT), anchors.countByStatus(ChainAnchor.Status.CONFIRMED),
                anchors.countByStatus(ChainAnchor.Status.FAILED),
                anchors.findByOrderBySequenceDesc(PageRequest.of(0, 20)).stream().map(Anchor::from).toList());
    }

    @Transactional
    public Anchor retry(UUID id) {
        ChainAnchor anchor = anchors.findById(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "ANCHOR_NOT_FOUND", "Constancia no encontrada"));
        if (anchor.getStatus() != ChainAnchor.Status.FAILED) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_FAILED", "Solo se reintentan las constancias fallidas");
        }
        anchor.retry(clock.instant());
        return Anchor.from(anchor);
    }
}

package com.barboya.safety;

import com.barboya.audit.AuditAction;
import com.barboya.audit.AuditService;
import com.barboya.common.ApiException;
import com.barboya.common.ClientInfo;
import com.barboya.common.Contacts;
import com.barboya.config.SafetyProperties;
import com.barboya.notifications.MailRequested;
import com.barboya.notifications.MailService;
import com.barboya.notifications.NotificationService;
import com.barboya.safety.SafetyDtos.Closed;
import com.barboya.safety.SafetyDtos.Contact;
import com.barboya.safety.SafetyDtos.Current;
import com.barboya.safety.SafetyDtos.Location;
import com.barboya.safety.SafetyDtos.MyAlert;
import com.barboya.safety.SafetyDtos.NewContact;
import com.barboya.safety.SafetyDtos.Numbers;
import com.barboya.safety.SafetyDtos.Position;
import com.barboya.safety.SafetyDtos.Shared;
import com.barboya.safety.SafetyDtos.StaffAlert;
import com.barboya.safety.SosAlert.EndedBy;
import com.barboya.safety.SosAlert.Status;
import com.barboya.users.Role;
import com.barboya.users.User;
import com.barboya.users.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Boton SOS. Comparte la ultima posicion con quien tenga el enlace de la alerta
 * hasta que la persona la cierre, alguien la marque como atendida o pase el
 * tiempo maximo. <strong>No avisa a la policia:</strong> para eso hay que llamar.
 */
@Service
@Transactional
public class SafetyService {

    static final int MAX_CONTACTS = 3;
    /** Cuanto sigue diciendo el enlace como termino la alerta. */
    static final Duration LINK_AFTER_END = Duration.ofHours(24);
    static final Duration LOCATION_RETENTION = Duration.ofDays(30);
    private static final Duration RECENT = Duration.ofHours(1);

    private final EmergencyContactRepository contacts;
    private final SosAlertRepository alerts;
    private final UserRepository users;
    private final SosLinks links;
    private final NotificationService notifications;
    private final MailService mail;
    private final AuditService audit;
    private final SafetyProperties settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SafetyService(EmergencyContactRepository contacts, SosAlertRepository alerts, UserRepository users,
                         SosLinks links, NotificationService notifications, MailService mail, AuditService audit,
                         SafetyProperties settings, ApplicationEventPublisher events, Clock clock) {
        this.contacts = contacts;
        this.alerts = alerts;
        this.users = users;
        this.links = links;
        this.notifications = notifications;
        this.mail = mail;
        this.audit = audit;
        this.settings = settings;
        this.events = events;
        this.clock = clock;
    }

    public Numbers numbers() {
        return new Numbers("123", settings.policeStation(), settings.policePhones());
    }

    @Transactional(readOnly = true)
    public List<Contact> contacts(UUID userId) {
        return contacts.findByUserIdOrderByCreatedAt(userId).stream().map(Contact::from).toList();
    }

    public Contact addContact(UUID userId, NewContact data) {
        // Bloqueo de la cuenta: dos altas a la vez no superan el limite
        User user = users.lockById(userId).orElseThrow();
        String phone = Contacts.phone(data.phone());
        if (!phone.matches("^\\+\\d{10,15}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Celular no valido");
        }
        if (phone.equals(user.getPhone())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "OWN_PHONE", "Agrega el celular de otra persona");
        }
        if (contacts.existsByUserIdAndPhone(userId, phone)) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTACT_EXISTS", "Ese celular ya esta en tus contactos");
        }
        if (contacts.findByUserIdOrderByCreatedAt(userId).size() >= MAX_CONTACTS) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_CONTACTS",
                    "Puedes tener maximo " + MAX_CONTACTS + " contactos");
        }
        String email = data.email() == null || data.email().isBlank() ? null : Contacts.email(data.email());
        return Contact.from(contacts.saveAndFlush(
                new EmergencyContact(userId, data.name().trim(), phone, email, clock.instant())));
    }

    public void removeContact(UUID userId, UUID id) {
        contacts.delete(contacts.findById(id).filter(c -> c.getUserId().equals(userId)).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "CONTACT_NOT_FOUND", "Contacto no encontrado")));
    }

    @Transactional(readOnly = true)
    public Current current(UUID userId) {
        var last = alerts.findFirstByUserIdOrderByStartedAtDesc(userId).orElse(null);
        if (last == null) {
            return new Current(null, null);
        }
        if (last.getStatus() == Status.ACTIVE) {
            return new Current(mine(last, 0), null);
        }
        boolean recent = last.getEndedAt().plus(RECENT).isAfter(clock.instant());
        return new Current(null, recent
                ? new Closed(last.getStatus(), last.getEndedBy(), last.getEndedAt(), last.getClosingNote()) : null);
    }

    /** Repetirlo devuelve la alerta que ya esta activa. Funciona aunque no haya ubicacion. */
    public MyAlert start(UUID userId, Position position, ClientInfo client) {
        User user = users.lockById(userId).orElseThrow();
        var existing = alerts.findByUserIdAndStatus(userId, Status.ACTIVE);
        if (existing.isPresent()) {
            return mine(existing.get(), 0);
        }
        Instant now = clock.instant();
        SosAlert alert = new SosAlert(userId, now);
        if (position != null) {
            alert.locate(position.latitude(), position.longitude(), position.accuracyM(), now);
        }
        alerts.saveAndFlush(alert);
        audit.record(AuditAction.SOS_STARTED, userId, userId, alert.getId().toString(), client);
        users.findByRoleIn(List.of(Role.ADMIN, Role.SUPERADMIN)).forEach(staff -> notifications.add(
                staff.getId(), "SOS activo", "Una persona activó el botón SOS. Revísalo ahora.", "/admin/sos",
                "sos-" + alert.getId()));
        int emailed = writeToContacts(userId, "Alerta SOS de " + user.getFullName(),
                user.getFullName() + " activó el botón SOS en BarboYa y te tiene como contacto de confianza.\n\n"
                        + "Ubicación en vivo: " + link(alert) + "\n\nLlama a " + user.getPhone()
                        + ". Si es una emergencia llama al 123.");
        return mine(alert, emailed);
    }

    public void locate(UUID userId, Position position) {
        SosAlert alert = requireActive(userId);
        alert.locate(position.latitude(), position.longitude(), position.accuracyM(), clock.instant());
    }

    public void imSafe(UUID userId, ClientInfo client) {
        close(requireActive(userId), Status.SAFE, EndedBy.USER, null);
        audit.record(AuditAction.SOS_ENDED, userId, userId, "la persona indico que esta a salvo", client);
    }

    @Transactional(readOnly = true)
    public Shared shared(String token) {
        SosAlert alert = byToken(token, false);
        User user = users.findById(alert.getUserId()).orElseThrow(SafetyService::linkNotFound);
        boolean active = alert.getStatus() == Status.ACTIVE;
        return new Shared(user.getFullName(), active ? user.getPhone() : null, alert.getStatus(),
                alert.getStartedAt(), alert.getEndedAt(), alert.getEndedBy(), alert.getAcknowledgedAt() != null,
                active ? Location.from(alert) : null, numbers());
    }

    /** Un contacto avisa que vio la alerta; la ubicacion se sigue compartiendo. */
    public void acknowledge(String token) {
        SosAlert alert = requireOpen(byToken(token, true));
        if (alert.getAcknowledgedAt() == null) {
            alert.acknowledge(clock.instant());
            notifications.add(alert.getUserId(), "SOS", "Un contacto vio tu alerta y va a ayudarte.", "/emergencia",
                    "sos-" + alert.getId());
        }
    }

    public void attendedByContact(String token, ClientInfo client) {
        SosAlert alert = requireOpen(byToken(token, true));
        close(alert, Status.ATTENDED, EndedBy.CONTACT, null);
        audit.record(AuditAction.SOS_ATTENDED, null, alert.getUserId(), "desde el enlace de contacto", client);
        notifications.add(alert.getUserId(), "SOS",
                "Un contacto marcó tu alerta como atendida. Si aún necesitas ayuda, actívala de nuevo.",
                "/emergencia", "sos-" + alert.getId());
    }

    @Transactional(readOnly = true)
    public long activeCount() {
        return alerts.countByStatus(Status.ACTIVE);
    }

    /** Lo que ve el equipo. La primera vez que alguien abre una alerta queda auditado. */
    public List<StaffAlert> activeForStaff(UUID staffId, ClientInfo client) {
        List<SosAlert> active = alerts.findByStatusOrderByStartedAt(Status.ACTIVE);
        List<UUID> owners = active.stream().map(SosAlert::getUserId).toList();
        Map<UUID, User> people = users.findAllById(owners).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<UUID, List<Contact>> theirs = contacts.findByUserIdInOrderByCreatedAt(owners).stream()
                .collect(Collectors.groupingBy(EmergencyContact::getUserId,
                        Collectors.mapping(Contact::from, Collectors.toList())));
        active.forEach(a -> audit.recordOnce(AuditAction.SOS_VIEWED, staffId, a.getUserId(), a.getId().toString(),
                client));
        return active.stream().map(a -> {
            User user = people.get(a.getUserId());
            return new StaffAlert(a.getId(), user.getFullName(), user.getPhone(), user.getRole().name(),
                    a.getStartedAt(), a.getAcknowledgedAt(), Location.from(a),
                    theirs.getOrDefault(a.getUserId(), List.of()));
        }).toList();
    }

    public void attendedByStaff(UUID staffId, UUID alertId, String note, ClientInfo client) {
        SosAlert alert = requireOpen(alerts.lockById(alertId).orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "Alerta no encontrada")));
        close(alert, Status.ATTENDED, EndedBy.STAFF, note.trim());
        audit.record(AuditAction.SOS_ATTENDED, staffId, alert.getUserId(), note.trim(), client);
        notifications.add(alert.getUserId(), "SOS",
                "El equipo marcó tu alerta como atendida. Si aún necesitas ayuda, actívala de nuevo.",
                "/emergencia", "sos-" + alert.getId());
    }

    /** Ninguna ubicacion se comparte para siempre, ni se conserva de mas. */
    @Scheduled(fixedDelayString = "PT5M")
    public void expire() {
        Instant now = clock.instant();
        alerts.findByStatusAndStartedAtBefore(Status.ACTIVE, now.minus(settings.maxDuration()))
                .forEach(alert -> {
                    close(alert, Status.EXPIRED, EndedBy.SYSTEM, null);
                    notifications.add(alert.getUserId(), "SOS",
                            "Tu alerta se cerró por el tiempo máximo. Si aún necesitas ayuda, actívala de nuevo.",
                            "/emergencia", "sos-" + alert.getId());
                });
        alerts.forgetLocationsEndedBefore(now.minus(LOCATION_RETENTION));
    }

    /** Al eliminar la cuenta. */
    public void forget(UUID userId) {
        alerts.findByUserIdAndStatus(userId, Status.ACTIVE)
                .ifPresent(alert -> close(alert, Status.SAFE, EndedBy.USER, null));
        alerts.flush();
        alerts.forgetLocationsOf(userId);
        contacts.deleteByUser(userId);
    }

    private void close(SosAlert alert, Status status, EndedBy by, String note) {
        alert.end(status, by, note, clock.instant());
        String name = users.findById(alert.getUserId()).map(User::getFullName).orElse("Tu contacto");
        writeToContacts(alert.getUserId(), "Terminó la alerta SOS de " + name,
                "La alerta SOS de " + name + " se cerró y su ubicación ya no se comparte. "
                        + "Confirma que se encuentra bien.");
    }

    /** @return cuantos correos se pidieron; cero si no hay correo o direccion publica configurados */
    private int writeToContacts(UUID userId, String subject, String text) {
        if (settings.publicUrl().isBlank() || !mail.isConfigured()) {
            return 0;
        }
        List<String> addresses = contacts.findByUserIdOrderByCreatedAt(userId).stream()
                .map(EmergencyContact::getEmail).filter(java.util.Objects::nonNull).toList();
        addresses.forEach(to -> events.publishEvent(new MailRequested(to, subject, text)));
        return addresses.size();
    }

    private String link(SosAlert alert) {
        return settings.publicUrl().replaceAll("/+$", "") + "/sos#" + links.token(alert.getId());
    }

    private MyAlert mine(SosAlert a, int emailed) {
        return new MyAlert(a.getId(), a.getStartedAt(), a.getLocatedAt(), a.getAcknowledgedAt(),
                links.token(a.getId()), emailed);
    }

    private SosAlert byToken(String token, boolean lock) {
        UUID id = links.alertId(token).orElseThrow(SafetyService::linkNotFound);
        SosAlert alert = (lock ? alerts.lockById(id) : alerts.findById(id))
                .orElseThrow(SafetyService::linkNotFound);
        if (alert.getEndedAt() != null && alert.getEndedAt().plus(LINK_AFTER_END).isBefore(clock.instant())) {
            throw linkNotFound();
        }
        return alert;
    }

    private SosAlert requireActive(UUID userId) {
        return alerts.findByUserIdAndStatus(userId, Status.ACTIVE).orElseThrow(() -> new ApiException(
                HttpStatus.CONFLICT, "NO_ACTIVE_ALERT", "No tienes una alerta activa"));
    }

    private static SosAlert requireOpen(SosAlert alert) {
        if (alert.getStatus() != Status.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "ALERT_CLOSED", "Esta alerta ya se cerro");
        }
        return alert;
    }

    private static ApiException linkNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "LINK_NOT_FOUND", "Este enlace no es valido o ya vencio");
    }
}

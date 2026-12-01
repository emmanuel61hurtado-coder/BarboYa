package com.barboya.auth;

import com.barboya.audit.AuditAction;
import com.barboya.audit.AuditService;
import com.barboya.common.ApiException;
import com.barboya.common.ClientInfo;
import com.barboya.config.AppProperties;
import com.barboya.files.EncryptedFileStorage;
import com.barboya.notifications.MailRequested;
import com.barboya.security.SecretKeys;
import com.barboya.users.User;
import com.barboya.users.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Segundo factor con una aplicacion de autenticacion y codigos de respaldo. Los
 * metodos que cuentan fallos usan {@code noRollbackFor}.
 */
@Service
@Transactional(noRollbackFor = ApiException.class)
public class MfaService {

    public record Status(boolean enabled, long recoveryCodesLeft, boolean setupRequired) {
    }

    public record Setup(String secret, String uri) {

        @Override
        public String toString() {
            return "Setup[]";
        }
    }

    private static final int RECOVERY_CODES = 10;
    private static final Pattern TOTP_CODE = Pattern.compile("\\d{6}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final RecoveryCodeRepository recoveryCodes;
    private final AuthSessionRepository sessions;
    private final EncryptedFileStorage cipher;
    private final LoginGuard guard;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final boolean requiredForStaff;
    private final Clock clock;

    public MfaService(UserRepository users, RecoveryCodeRepository recoveryCodes, AuthSessionRepository sessions,
                      EncryptedFileStorage cipher, LoginGuard guard, AuditService audit,
                      ApplicationEventPublisher events, AppProperties properties, Clock clock) {
        this.users = users;
        this.recoveryCodes = recoveryCodes;
        this.sessions = sessions;
        this.cipher = cipher;
        this.guard = guard;
        this.audit = audit;
        this.events = events;
        this.requiredForStaff = properties.security().requireStaffMfa();
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Status status(UUID userId) {
        User user = users.findById(userId).orElseThrow();
        boolean enabled = user.getMfaEnabledAt() != null;
        return new Status(enabled, recoveryCodes.countByUserIdAndUsedAtIsNull(userId),
                requiredForStaff && user.getRole().isStaff() && !enabled);
    }

    /** Crea un secreto pendiente; no se activa hasta confirmar un codigo. */
    public Setup setup(UUID userId) {
        User user = lock(userId);
        if (user.getMfaEnabledAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED", "El segundo factor ya esta activo");
        }
        byte[] secret = new byte[20];
        RANDOM.nextBytes(secret);
        user.setMfaSecret(cipher.seal(context(userId), secret));
        String encoded = Totp.base32(secret);
        String label = URLEncoder.encode(user.getEmail(), StandardCharsets.UTF_8);
        return new Setup(encoded, "otpauth://totp/BarboYa:" + label + "?secret=" + encoded
                + "&issuer=BarboYa&algorithm=SHA1&digits=6&period=" + Totp.STEP_SECONDS);
    }

    /** @return los codigos de respaldo, que no se vuelven a mostrar */
    public List<String> enable(UUID userId, UUID sessionId, String code, ClientInfo client) {
        User user = lock(userId);
        if (user.getMfaEnabledAt() != null || user.getMfaSecret() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_NOT_PENDING", "Empieza de nuevo la activacion");
        }
        Instant now = clock.instant();
        requireUnlocked(user, now);
        if (!acceptTotp(user, code.trim(), now)) {
            guard.fail(user, now);
            throw wrongCode();
        }
        user.setFailedLogins(0);
        user.setMfaEnabledAt(now);
        // Quien tuviera una sesion abierta debe volver a entrar, ya con el segundo factor
        sessions.revokeOthers(userId, sessionId, now);
        audit.record(AuditAction.MFA_ENABLED, userId, userId, null, client);
        notify(user, "Activaste el segundo factor", "Desde ahora para ingresar se pide ademas un codigo.");
        return newRecoveryCodes(userId, now);
    }

    public List<String> regenerate(UUID userId, String code, ClientInfo client) {
        User user = requireCode(userId, code, client);
        audit.record(AuditAction.MFA_RECOVERY_REGENERATED, userId, userId, null, client);
        notify(user, "Nuevos codigos de respaldo", "Se generaron codigos nuevos; los anteriores ya no sirven.");
        return newRecoveryCodes(userId, clock.instant());
    }

    public void disable(UUID userId, String code, ClientInfo client) {
        User user = requireCode(userId, code, client);
        clear(user);
        audit.record(AuditAction.MFA_DISABLED, userId, userId, null, client);
        notify(user, "Desactivaste el segundo factor", "Ahora para ingresar basta tu contrasena.");
    }

    /** Para quien perdio el telefono y los codigos. Cierra todas sus sesiones. */
    public void reset(UUID staffId, UUID targetId, String reason, ClientInfo client) {
        if (staffId.equals(targetId)) {
            throw new ApiException(HttpStatus.CONFLICT, "OWN_ACCOUNT",
                    "Pide a otro superadministrador que restablezca tu segundo factor");
        }
        User user = users.lockById(targetId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Usuario no encontrado"));
        if (user.getMfaEnabledAt() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_NOT_ENABLED", "Esa cuenta no tiene segundo factor");
        }
        clear(user);
        sessions.revokeAll(targetId, clock.instant());
        audit.record(AuditAction.MFA_RESET_BY_STAFF, staffId, targetId, reason, client);
        notify(user, "Se retiro tu segundo factor", "El equipo de BarboYa retiro el segundo factor de tu cuenta. "
                + "Motivo: " + reason + ". Si no lo pediste, cambia tu contrasena y activalo de nuevo.");
    }

    /** Al eliminar la cuenta. */
    public void forget(UUID userId) {
        clear(lock(userId));
    }

    /** Comprueba un codigo de la aplicacion o uno de respaldo y lo gasta. No cuenta fallos. */
    boolean accept(User user, String code, ClientInfo client) {
        Instant now = clock.instant();
        String value = code.trim();
        if (TOTP_CODE.matcher(value).matches()) {
            return acceptTotp(user, value, now);
        }
        var recovery = recoveryCodes.findByUserIdAndCodeHashAndUsedAtIsNull(user.getId(), fingerprint(value));
        recovery.ifPresent(found -> {
            found.use(now);
            audit.record(AuditAction.MFA_RECOVERY_USED, user.getId(), user.getId(), null, client);
            notify(user, "Usaste un codigo de respaldo",
                    "Se ingreso con un codigo de respaldo. Si no fuiste tu, cambia tu contrasena.");
        });
        return recovery.isPresent();
    }

    private User requireCode(UUID userId, String code, ClientInfo client) {
        User user = lock(userId);
        if (user.getMfaEnabledAt() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "MFA_NOT_ENABLED", "El segundo factor no esta activo");
        }
        Instant now = clock.instant();
        requireUnlocked(user, now);
        if (!accept(user, code, client)) {
            guard.fail(user, now);
            throw wrongCode();
        }
        user.setFailedLogins(0);
        return user;
    }

    private boolean acceptTotp(User user, String code, Instant now) {
        var step = Totp.match(cipher.open(context(user.getId()), user.getMfaSecret()), code, now,
                user.getMfaLastStep());
        step.ifPresent(user::setMfaLastStep);
        return step.isPresent();
    }

    private List<String> newRecoveryCodes(UUID userId, Instant now) {
        recoveryCodes.deleteByUser(userId);
        List<String> codes = Stream.generate(() -> {
            byte[] bytes = new byte[10];
            RANDOM.nextBytes(bytes);
            return String.join("-", Totp.base32(bytes).split("(?<=\\G.{4})"));
        }).limit(RECOVERY_CODES).toList();
        recoveryCodes.saveAll(codes.stream()
                .map(code -> new RecoveryCode(userId, fingerprint(code), now)).toList());
        return codes;
    }

    /** Sin importar mayusculas, espacios o guiones al escribirlo. */
    private static String fingerprint(String code) {
        return SecretKeys.sha256(code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT));
    }

    private void clear(User user) {
        user.setMfaSecret(null);
        user.setMfaEnabledAt(null);
        user.setMfaLastStep(null);
        recoveryCodes.deleteByUser(user.getId());
    }

    private User lock(UUID userId) {
        return users.lockById(userId).orElseThrow();
    }

    private void notify(User user, String subject, String text) {
        events.publishEvent(new MailRequested(user.getEmail(), subject + " en BarboYa", text));
    }

    private static void requireUnlocked(User user, Instant now) {
        if (user.isLocked(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "MFA_LOCKED",
                    "Demasiados intentos; espera unos minutos");
        }
    }

    private static ApiException wrongCode() {
        return new ApiException(HttpStatus.BAD_REQUEST, "MFA_INVALID",
                "Codigo incorrecto o ya usado. Espera el siguiente e intenta de nuevo");
    }

    private static String context(UUID userId) {
        return "mfa:" + userId;
    }
}

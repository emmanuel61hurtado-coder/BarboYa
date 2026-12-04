package com.barboya.safety;

import com.barboya.security.SecretKeys;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Enlace para los contactos: el identificador de la alerta firmado con la clave
 * del servidor. No se puede adivinar ni fabricar, y no hay que guardarlo.
 */
@Component
class SosLinks {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final SecretKeys keys;

    SosLinks(SecretKeys keys) {
        this.keys = keys;
    }

    String token(UUID alertId) {
        byte[] id = ByteBuffer.allocate(16).putLong(alertId.getMostSignificantBits())
                .putLong(alertId.getLeastSignificantBits()).array();
        return ENCODER.encodeToString(id) + "." + signature(alertId);
    }

    Optional<UUID> alertId(String token) {
        if (token == null || token.length() > 100) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2 || parts[0].length() != 22) {
            return Optional.empty();
        }
        try {
            ByteBuffer bytes = ByteBuffer.wrap(Base64.getUrlDecoder().decode(parts[0]));
            UUID id = new UUID(bytes.getLong(), bytes.getLong());
            return MessageDigest.isEqual(signature(id).getBytes(StandardCharsets.UTF_8),
                    parts[1].getBytes(StandardCharsets.UTF_8)) ? Optional.of(id) : Optional.empty();
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private String signature(UUID alertId) {
        return keys.codeFingerprint("sos-link:" + alertId);
    }
}

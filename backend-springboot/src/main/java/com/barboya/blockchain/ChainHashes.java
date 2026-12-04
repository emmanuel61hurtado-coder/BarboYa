package com.barboya.blockchain;

import org.web3j.crypto.Hash;
import org.web3j.utils.Numeric;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Resumenes con una sal secreta: quien mire la cadena no puede averiguar a que
 * pedido o persona corresponden ni probar identificadores.
 */
final class ChainHashes {

    private final String salt;

    ChainHashes(String salt) {
        this.salt = salt;
    }

    String order(UUID orderId) {
        return hash("order", orderId.toString());
    }

    /** Lo que quedo acordado al entregar: cambiar cualquier dato cambia el resumen. */
    String delivery(UUID orderId, int totalCop, Instant deliveredAt) {
        return hash("delivery", orderId + "|" + totalCop + "|" + deliveredAt.getEpochSecond());
    }

    String rating(UUID ratingId) {
        return hash("rating", ratingId.toString());
    }

    String subject(String type, UUID targetId) {
        return hash("subject", type + "|" + targetId);
    }

    private String hash(String domain, String value) {
        byte[] input = (salt + "|" + domain + "|" + value).getBytes(StandardCharsets.UTF_8);
        return Numeric.toHexString(Hash.sha3(input));
    }
}

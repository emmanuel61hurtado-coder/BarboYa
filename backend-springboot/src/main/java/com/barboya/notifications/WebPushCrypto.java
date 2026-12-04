package com.barboya.notifications;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Cifrado de mensajes Web Push (RFC 8291 sobre RFC 8188) y firma VAPID (RFC 8292)
 * con la criptografia del JDK. El servicio de avisos no puede leer el contenido.
 */
final class WebPushCrypto {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final int RECORD_SIZE = 4096;

    private WebPushCrypto() {
    }

    /**
     * @param uaPublic      clave publica del navegador (65 bytes sin comprimir)
     * @param auth          secreto del navegador (16 bytes)
     * @param senderPrivate clave efimera del envio y su publica
     * @param salt          16 bytes aleatorios, distintos en cada envio
     */
    static byte[] encrypt(byte[] message, byte[] uaPublic, byte[] auth, PrivateKey senderPrivate,
                          byte[] senderPublic, byte[] salt) throws GeneralSecurityException {
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(senderPrivate);
        agreement.doPhase(publicKey(uaPublic), true);
        byte[] keyInfo = concat(text("WebPush: info\0"), uaPublic, senderPublic);
        byte[] material = expand(hmac(auth, agreement.generateSecret()), keyInfo, 32);
        byte[] pseudoRandom = hmac(salt, material);
        byte[] key = expand(pseudoRandom, text("Content-Encoding: aes128gcm\0"), 16);
        byte[] nonce = expand(pseudoRandom, text("Content-Encoding: nonce\0"), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        // El byte 2 marca el unico y ultimo registro
        byte[] encrypted = cipher.doFinal(concat(message, new byte[]{2}));
        byte[] header = ByteBuffer.allocate(salt.length + 5)
                .put(salt).putInt(RECORD_SIZE).put((byte) senderPublic.length).array();
        return concat(header, senderPublic, encrypted);
    }

    /** Token que identifica a este servidor ante el servicio de avisos. */
    static String vapidToken(String audience, String subject, long expiresAt, PrivateKey key)
            throws GeneralSecurityException {
        String content = base64(text("{\"typ\":\"JWT\",\"alg\":\"ES256\"}")) + "."
                + base64(text("{\"aud\":\"" + audience + "\",\"exp\":" + expiresAt + ",\"sub\":\"" + subject + "\"}"));
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(key);
        signature.update(text(content));
        return content + "." + base64(signature.sign());
    }

    static PublicKey publicKey(byte[] point) throws GeneralSecurityException {
        if (point.length != 65 || point[0] != 4) {
            throw new GeneralSecurityException("Clave publica no valida");
        }
        ECPoint position = new ECPoint(new BigInteger(1, Arrays.copyOfRange(point, 1, 33)),
                new BigInteger(1, Arrays.copyOfRange(point, 33, 65)));
        return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(position, curve()));
    }

    static PrivateKey privateKey(byte[] scalar) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(
                new ECPrivateKeySpec(new BigInteger(1, scalar), curve()));
    }

    /** Punto sin comprimir de una clave publica EC. */
    static byte[] encode(java.security.interfaces.ECPublicKey key) {
        return concat(new byte[]{4}, fixed(key.getW().getAffineX()), fixed(key.getW().getAffineY()));
    }

    static byte[] decode(String base64Url) {
        return Base64.getUrlDecoder().decode(base64Url);
    }

    static String base64(byte[] bytes) {
        return ENCODER.encodeToString(bytes);
    }

    private static ECParameterSpec curve() throws GeneralSecurityException {
        AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
        parameters.init(new ECGenParameterSpec("secp256r1"));
        return parameters.getParameterSpec(ECParameterSpec.class);
    }

    private static byte[] fixed(BigInteger value) {
        byte[] bytes = value.toByteArray();
        byte[] result = new byte[32];
        int length = Math.min(bytes.length, 32);
        System.arraycopy(bytes, bytes.length - length, result, 32 - length, length);
        return result;
    }

    /** HKDF-Expand de un solo bloque (hasta 32 bytes). */
    private static byte[] expand(byte[] key, byte[] info, int length) throws GeneralSecurityException {
        return Arrays.copyOf(hmac(key, concat(info, new byte[]{1})), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] text(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}

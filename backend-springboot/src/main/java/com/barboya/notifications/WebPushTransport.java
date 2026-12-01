package com.barboya.notifications;

import com.barboya.config.PushProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Clock;
import java.time.Duration;

@Component
class WebPushTransport implements PushTransport {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final PushProperties settings;
    private final Clock clock;
    // No sigue redirecciones: solo se llama a las direcciones ya admitidas
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    WebPushTransport(PushProperties settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    @Override
    public int send(PushSubscription to, byte[] message) throws IOException, InterruptedException {
        URI endpoint = URI.create(to.getEndpoint());
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
            KeyPair once = generator.generateKeyPair();
            byte[] salt = new byte[16];
            RANDOM.nextBytes(salt);
            byte[] body = WebPushCrypto.encrypt(message, WebPushCrypto.decode(to.getP256dh()),
                    WebPushCrypto.decode(to.getAuth()), once.getPrivate(),
                    WebPushCrypto.encode((ECPublicKey) once.getPublic()), salt);
            String token = WebPushCrypto.vapidToken(endpoint.getScheme() + "://" + endpoint.getHost(),
                    settings.subject(), clock.instant().plus(Duration.ofHours(12)).getEpochSecond(),
                    WebPushCrypto.privateKey(WebPushCrypto.decode(settings.privateKey())));
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(TIMEOUT)
                    .header("Authorization", "vapid t=" + token + ", k=" + settings.publicKey())
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "3600")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IOException("No se pudo preparar el aviso", ex);
        }
    }
}

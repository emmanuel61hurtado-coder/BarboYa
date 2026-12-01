package com.barboya.notifications;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.Signature;

import static com.barboya.notifications.WebPushCrypto.base64;
import static com.barboya.notifications.WebPushCrypto.decode;
import static org.assertj.core.api.Assertions.assertThat;

class WebPushTest {

    // Valores del apendice A de la RFC 8291
    private static final String UA_PUBLIC =
            "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    private static final String SENDER_PRIVATE = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";
    private static final String SENDER_PUBLIC =
            "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";

    @Test
    void theEncryptionMatchesTheStandardExample() throws Exception {
        byte[] body = WebPushCrypto.encrypt(
                "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                decode(UA_PUBLIC), decode("BTBZMqHH6r4Tts7J_aSIgg"),
                WebPushCrypto.privateKey(decode(SENDER_PRIVATE)), decode(SENDER_PUBLIC),
                decode("DGv6ra1nlYgDCS1FRnbzlw"));

        assertThat(base64(body)).isEqualTo("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
                + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXL"
                + "WyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void theServerTokenIsSignedWithItsKey() throws Exception {
        String token = WebPushCrypto.vapidToken("https://fcm.googleapis.com", "mailto:a@barboya.test", 123,
                WebPushCrypto.privateKey(decode(SENDER_PRIVATE)));
        String[] parts = token.split("\\.");

        assertThat(new String(decode(parts[1]), StandardCharsets.UTF_8))
                .contains("\"aud\":\"https://fcm.googleapis.com\"", "\"exp\":123");
        Signature check = Signature.getInstance("SHA256withECDSAinP1363Format");
        check.initVerify(WebPushCrypto.publicKey(decode(SENDER_PUBLIC)));
        check.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.UTF_8));
        assertThat(check.verify(decode(parts[2]))).isTrue();
    }

    @Test
    void onlyBrowserPushServicesAreAccepted() {
        assertThat(NotificationService.isPushService("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
        assertThat(NotificationService.isPushService("https://updates.push.services.mozilla.com/wpush/v2/x"))
                .isTrue();
        assertThat(NotificationService.isPushService("https://web.push.apple.com/abc")).isTrue();
        for (String bad : new String[]{"http://fcm.googleapis.com/x", "https://localhost/x",
                "https://127.0.0.1/x", "https://fcm.googleapis.com.atacante.com/x", "https://atacantepush.apple.com/x",
                "https://fcm.googleapis.com:8443/x", "https://a@fcm.googleapis.com/x", "no es una direccion"}) {
            assertThat(NotificationService.isPushService(bad)).as(bad).isFalse();
        }
    }
}

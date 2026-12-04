package com.barboya.notifications;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Avisos de extremo a extremo; solo el envio al servicio del navegador se sustituye. */
@TestPropertySource(properties = {
        "barboya.push.public-key=BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8",
        "barboya.push.private-key=yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw",
        "barboya.push.subject=mailto:avisos@barboya.test"})
class NotificationFlowTest extends CommerceFixtures {

    private static final String KEY =
            "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";

    @Autowired private JdbcTemplate jdbc;
    @MockBean private PushTransport transport;

    @BeforeEach
    void accepted() throws Exception {
        reset(transport);
        when(transport.send(any(), any())).thenReturn(201);
    }

    private ResultActions subscribe(Account account, String endpoint) throws Exception {
        return mvc.perform(put("/api/v1/notifications/push").header("Authorization", account.bearer())
                .contentType("application/json").content(json.writeValueAsString(
                        Map.of("endpoint", endpoint, "p256dh", KEY, "auth", "BTBZMqHH6r4Tts7J_aSIgg"))));
    }

    private ResultActions inbox(Account account) throws Exception {
        return mvc.perform(get("/api/v1/notifications").header("Authorization", account.bearer()));
    }

    private String order(Shop shop, Account customer) throws Exception {
        UUID product = addProduct(shop, "Plato", 8000, null);
        JsonNode order = placed(customer, orderData(shop, product, 1, "PICKUP", 8000));
        return order.get("id").asText();
    }

    private static String endpoint() {
        return "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
    }

    private int devices(Account account) {
        return jdbc.queryForObject("select count(*) from push_subscriptions where user_id = ?", Integer.class,
                account.id());
    }

    @Test
    void eachPersonHearsAboutWhatOthersDo() throws Exception {
        Shop shop = openShop("Avisos " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        String id = order(shop, customer);

        inbox(shop.owner()).andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].body").value("Tienes un pedido nuevo."))
                .andExpect(jsonPath("$.items[0].url").value("/recibidos"));
        inbox(customer).andExpect(jsonPath("$.unread").value(0));

        merchantAction(shop, id, "accept", Map.of("prepMinutes", 5));
        merchantAction(shop, id, "ready", Map.of());

        // El segundo aviso del mismo pedido reemplaza al que no se habia leido
        inbox(customer).andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].body").value("Ya puedes recoger tu pedido."))
                .andExpect(jsonPath("$.items[0].url").value("/pedidos/" + id));
        mvc.perform(postJson("/api/v1/notifications/read", Map.of()).header("Authorization", customer.bearer()))
                .andExpect(status().isNoContent());
        inbox(customer).andExpect(jsonPath("$.unread").value(0)).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void aSubscribedDeviceReceivesTheNoticeWithoutPersonalData() throws Exception {
        Shop shop = openShop("Push " + UUID.randomUUID());
        subscribe(shop.owner(), endpoint()).andExpect(status().isNoContent());

        order(shop, register(Role.CUSTOMER));

        ArgumentCaptor<byte[]> message = ArgumentCaptor.forClass(byte[].class);
        verify(transport, timeout(3000)).send(any(), message.capture());
        assertThat(new String(message.getValue(), StandardCharsets.UTF_8))
                .contains("Tienes un pedido nuevo.", "/recibidos")
                .doesNotContain("Persona de Prueba", "Calle");
    }

    @Test
    void closingTheSessionStopsTheNoticesToThatDevice() throws Exception {
        Shop shop = openShop("Salida " + UUID.randomUUID());
        subscribe(shop.owner(), endpoint()).andExpect(status().isNoContent());
        UUID product = addProduct(shop, "Plato", 8000, null);
        jdbc.update("update auth_sessions set revoked_at = now() where user_id = ?", shop.owner().id());

        placed(register(Role.CUSTOMER), orderData(shop, product, 1, "PICKUP", 8000));

        verify(transport, after(800).never()).send(any(), any());
        assertThat(devices(shop.owner())).isZero();
    }

    @Test
    void aDeviceThatNoLongerExistsIsForgotten() throws Exception {
        Shop shop = openShop("Baja " + UUID.randomUUID());
        subscribe(shop.owner(), endpoint()).andExpect(status().isNoContent());
        when(transport.send(any(), any())).thenReturn(410);

        order(shop, register(Role.CUSTOMER));

        verify(transport, timeout(3000)).send(any(), any());
        for (int i = 0; i < 40 && devices(shop.owner()) > 0; i++) {
            Thread.sleep(50);
        }
        assertThat(devices(shop.owner())).isZero();
    }

    @Test
    void theServerOnlyAcceptsRealPushServicesAndForgetsDeletedAccounts() throws Exception {
        Account customer = register(Role.CUSTOMER);
        subscribe(customer, "https://localhost/interno").andExpect(jsonPath("$.code").value("INVALID_SUBSCRIPTION"));
        mvc.perform(get("/api/v1/notifications/push").header("Authorization", customer.bearer()))
                .andExpect(jsonPath("$.enabled").value(true));
        for (int i = 0; i < 7; i++) {
            subscribe(customer, endpoint()).andExpect(status().isNoContent());
        }
        assertThat(devices(customer)).isEqualTo(5);

        mvc.perform(postJson("/api/v1/account/delete", Map.of("password", PASSWORD))
                .header("Authorization", customer.bearer())).andExpect(status().isNoContent());

        assertThat(devices(customer)).isZero();
        verify(transport, never()).send(any(), any());
    }
}

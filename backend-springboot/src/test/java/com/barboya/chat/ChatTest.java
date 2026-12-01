package com.barboya.chat;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatTest extends CommerceFixtures {

    @Autowired private JdbcTemplate jdbc;

    private record Order(Shop shop, Account customer, String id, String pin) {
    }

    private Order order() throws Exception {
        Shop shop = openShop("Chat " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        UUID product = addProduct(shop, "Plato", 8000, null);
        JsonNode order = placed(customer, orderData(shop, product, 1, "PICKUP", 8000));
        return new Order(shop, customer, order.get("id").asText(), order.get("deliveryPin").asText());
    }

    private ResultActions say(Account from, Order order, String to, String text) throws Exception {
        return mvc.perform(postJson("/api/v1/chat/orders/" + order.id(), Map.of("to", to, "body", text))
                .header("Authorization", from.bearer()));
    }

    private ResultActions read(Account account, String path) throws Exception {
        return mvc.perform(get("/api/v1" + path).header("Authorization", account.bearer()));
    }

    @Test
    void customerAndShopTalkAndEachSeesWhatIsUnread() throws Exception {
        Order order = order();
        say(order.customer(), order, "BUSINESS", "  Sin cebolla, por favor  ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.body").value("Sin cebolla, por favor"));

        read(order.shop().owner(), "/chat/unread")
                .andExpect(jsonPath("$[0].orderId").value(order.id()))
                .andExpect(jsonPath("$[0].count").value(1));
        read(order.shop().owner(), "/chat/orders/" + order.id())
                .andExpect(jsonPath("$[0].party").value("CUSTOMER"))
                .andExpect(jsonPath("$[0].messages[0].mine").value(false))
                .andExpect(jsonPath("$[0].unread").value(1));
        read(order.customer(), "/chat/orders/" + order.id())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].messages[0].mine").value(true))
                .andExpect(jsonPath("$[0].unread").value(0));

        mvc.perform(postJson("/api/v1/chat/orders/" + order.id() + "/read", Map.of("from", "CUSTOMER"))
                .header("Authorization", order.shop().owner().bearer())).andExpect(status().isNoContent());
        read(order.shop().owner(), "/chat/unread").andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void outsidersCannotReadOrWriteAndThereIsNoCourierToWriteTo() throws Exception {
        Order order = order();
        Account stranger = register(Role.CUSTOMER);

        read(stranger, "/chat/orders/" + order.id()).andExpect(status().isNotFound());
        say(stranger, order, "BUSINESS", "Hola").andExpect(status().isNotFound());
        say(order.customer(), order, "COURIER", "Hola").andExpect(jsonPath("$.code").value("NO_RECIPIENT"));
        say(order.customer(), order, "CUSTOMER", "Hola").andExpect(jsonPath("$.code").value("NO_RECIPIENT"));
        say(order.customer(), order, "BUSINESS", "   ").andExpect(status().isBadRequest());
        say(order.customer(), order, "BUSINESS", "x".repeat(501)).andExpect(status().isBadRequest());
        read(accountWithRole(Role.ADMIN), "/chat/orders/" + order.id()).andExpect(status().isNotFound());
    }

    @Test
    void aNewCourierDoesNotInheritTheConversation() throws Exception {
        Order order = order();
        Account first = register(Role.COURIER);
        Account second = register(Role.COURIER);
        assign(order, first);
        say(first, order, "CUSTOMER", "Voy en camino").andExpect(status().isCreated());
        read(order.customer(), "/chat/unread").andExpect(jsonPath("$.length()").value(1));

        assign(order, second);

        read(order.customer(), "/chat/unread").andExpect(jsonPath("$.length()").value(0));
        read(order.customer(), "/chat/orders/" + order.id())
                .andExpect(jsonPath("$[1].party").value("COURIER"))
                .andExpect(jsonPath("$[1].messages.length()").value(0));
        read(second, "/chat/orders/" + order.id()).andExpect(jsonPath("$[0].messages.length()").value(0));
        read(first, "/chat/orders/" + order.id()).andExpect(status().isNotFound());
    }

    private void assign(Order order, Account courier) {
        jdbc.update("update orders set courier_id = ? where id = ?::uuid", courier.id(), order.id());
    }

    @Test
    void theChatClosesSomeHoursAfterTheDelivery() throws Exception {
        Order order = order();
        merchantAction(order.shop(), order.id(), "accept", Map.of("prepMinutes", 5));
        merchantAction(order.shop(), order.id(), "ready", Map.of());
        merchantAction(order.shop(), order.id(), "deliver", Map.of("pin", order.pin())).andExpect(status().isOk());
        say(order.customer(), order, "BUSINESS", "Dejé las llaves").andExpect(status().isCreated());

        clock.advance(ChatService.AFTER_DELIVERY.plus(Duration.ofMinutes(1)));
        Account later = account(login(order.customer().email(), PASSWORD, "despues"));

        say(later, order, "BUSINESS", "¿Siguen ahí?").andExpect(jsonPath("$.code").value("CHAT_CLOSED"));
        read(later, "/chat/orders/" + order.id())
                .andExpect(jsonPath("$[0].open").value(false))
                .andExpect(jsonPath("$[0].messages.length()").value(1));
    }

    @Test
    void floodingIsStopped() throws Exception {
        Order order = order();
        for (int i = 0; i < ChatService.MAX_PER_WINDOW; i++) {
            say(order.customer(), order, "BUSINESS", "mensaje " + i).andExpect(status().isCreated());
        }

        say(order.customer(), order, "BUSINESS", "uno mas").andExpect(status().isTooManyRequests());
    }

    @Test
    void whatWasSaidCannotBeRewrittenAndStaffReadingItIsRecorded() throws Exception {
        Order order = order();
        say(order.customer(), order, "BUSINESS", "Texto original").andExpect(status().isCreated());

        assertThatThrownBy(() -> jdbc.update("update chat_messages set body = 'otro' where order_id = ?::uuid",
                order.id())).hasMessageContaining("no se modifica");
        assertThatThrownBy(() -> jdbc.update("delete from chat_messages where order_id = ?::uuid", order.id()))
                .hasMessageContaining("no se modifica");

        Account admin = accountWithRole(Role.ADMIN);
        read(order.customer(), "/admin/orders/" + order.id() + "/messages").andExpect(status().isForbidden());
        read(admin, "/admin/orders/" + order.id() + "/messages")
                .andExpect(jsonPath("$[0].body").value("Texto original"))
                .andExpect(jsonPath("$[0].from").value("CUSTOMER"));
        assertThat(jdbc.queryForObject("select count(*) from audit_events where action = 'CHAT_VIEWED' "
                + "and actor_id = ?", Integer.class, admin.id())).isEqualTo(1);
    }
}

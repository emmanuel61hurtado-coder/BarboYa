package com.barboya.returns;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReturnTest extends CommerceFixtures {

    @Autowired private JdbcTemplate jdbc;

    private record Sale(Shop shop, Account customer, String orderId, String itemId) {
    }

    /** Dos unidades de $10.000 entregadas, con comision del 10 %. */
    private Sale delivered(String category) throws Exception {
        Shop shop = openShop("Devolver " + UUID.randomUUID());
        Map<String, Object> data = new HashMap<>(businessData("Devolver " + UUID.randomUUID()));
        data.put("category", category);
        saveBusiness(shop.owner(), data).andExpect(status().isOk());
        Account customer = register(Role.CUSTOMER);
        UUID product = addProduct(shop, "Olla", 10000, null);
        JsonNode order = placed(customer, orderData(shop, product, 2, "PICKUP", 20000));
        String id = order.get("id").asText();
        merchantAction(shop, id, "accept", Map.of("prepMinutes", 5));
        merchantAction(shop, id, "ready", Map.of());
        merchantAction(shop, id, "deliver", Map.of("pin", order.get("deliveryPin").asText()))
                .andExpect(status().isOk());
        return new Sale(shop, customer, id, jdbc.queryForObject(
                "select id::text from order_items where order_id = ?::uuid", String.class, id));
    }

    private ResultActions send(Account account, String path, Object body) throws Exception {
        return mvc.perform(postJson("/api/v1" + path, body).header("Authorization", account.bearer()));
    }

    private ResultActions ask(Sale sale, String reason, int quantity) throws Exception {
        return send(sale.customer(), "/orders/" + sale.orderId() + "/returns", Map.of("reason", reason,
                "detail", "La olla llego con un golpe", "items",
                List.of(Map.of("itemId", sale.itemId(), "quantity", quantity))));
    }

    private String requested(Sale sale, int quantity) throws Exception {
        return body(ask(sale, "DEFECTIVE", quantity).andExpect(status().isCreated()).andReturn()).get("id").asText();
    }

    private long debt(Account merchant) {
        return jdbc.queryForObject("select coalesce(sum(debit_cop - credit_cop), 0) from ledger_lines "
                + "where account = 'RECEIVABLE' and party_id = ?", Long.class, merchant.id());
    }

    @Test
    void theCommissionIsCreditedOnlyWhenTheCustomerConfirmsTheMoney() throws Exception {
        Sale sale = delivered("OTHER");
        assertThat(debt(sale.shop().owner())).isEqualTo(2000);
        String id = requested(sale, 1);
        String merchant = "/merchant/returns/" + id;

        send(sale.shop().owner(), merchant + "/accept", Map.of()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        send(sale.shop().owner(), merchant + "/refund", Map.of("method", "NEQUI"))
                .andExpect(jsonPath("$.code").value("REFERENCE_REQUIRED"));
        send(sale.shop().owner(), merchant + "/refund", Map.of("method", "NEQUI", "reference", "M123"))
                .andExpect(jsonPath("$.status").value("REFUNDED"));
        assertThat(debt(sale.shop().owner())).isEqualTo(2000);

        send(sale.customer(), "/returns/" + id + "/confirm", Map.of())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.amountCop").value(10000))
                .andExpect(jsonPath("$.history.length()").value(4));

        assertThat(debt(sale.shop().owner())).isEqualTo(1000);
        send(sale.customer(), "/returns/" + id + "/confirm", Map.of())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
        assertThat(debt(sale.shop().owner())).isEqualTo(1000);
        assertThatThrownBy(() -> jdbc.update("update order_return_events set note = 'x'"))
                .hasMessageContaining("solo insercion");
    }

    @Test
    void onlyWhatWasBoughtAndNotYetReturnedCanBeRequested() throws Exception {
        Sale sale = delivered("OTHER");
        ask(sale, "DEFECTIVE", 3).andExpect(jsonPath("$.code").value("INVALID_ITEMS"));
        String id = requested(sale, 1);
        ask(sale, "DEFECTIVE", 1).andExpect(jsonPath("$.code").value("RETURN_IN_PROGRESS"));
        send(sale.shop().owner(), "/merchant/returns/" + id + "/reject", Map.of("note", "El producto salio bien"))
                .andExpect(jsonPath("$.response").value("El producto salio bien"));

        // Lo rechazado se puede volver a pedir completo
        ask(sale, "RETRACT", 2).andExpect(status().isCreated()).andExpect(jsonPath("$.amountCop").value(20000));
    }

    @Test
    void foodHasNoRetractAndTheDeadlinePasses() throws Exception {
        Sale food = delivered("RESTAURANT");
        mvc.perform(get("/api/v1/orders/" + food.orderId() + "/returns")
                        .header("Authorization", food.customer().bearer()))
                .andExpect(jsonPath("$.reasons.length()").value(3));
        ask(food, "RETRACT", 1).andExpect(jsonPath("$.code").value("REASON_UNAVAILABLE"));

        clock.advance(Duration.ofDays(15));
        Account later = account(login(food.customer().email(), PASSWORD, "despues"));
        send(later, "/orders/" + food.orderId() + "/returns", Map.of("reason", "DEFECTIVE",
                "detail", "La comida llego en mal estado",
                "items", List.of(Map.of("itemId", food.itemId(), "quantity", 1))))
                .andExpect(jsonPath("$.code").value("RETURN_CLOSED"));
    }

    @Test
    void strangersCannotActAndADisputeOpensACase() throws Exception {
        Sale sale = delivered("OTHER");
        String id = requested(sale, 2);
        Shop other = openShop("Ajeno " + UUID.randomUUID());

        send(other.owner(), "/merchant/returns/" + id + "/accept", Map.of()).andExpect(status().isNotFound());
        send(register(Role.CUSTOMER), "/returns/" + id + "/cancel", Map.of()).andExpect(status().isNotFound());
        send(sale.shop().owner(), "/returns/" + id + "/confirm", Map.of()).andExpect(status().isForbidden());

        send(sale.shop().owner(), "/merchant/returns/" + id + "/accept", Map.of());
        send(sale.shop().owner(), "/merchant/returns/" + id + "/refund", Map.of("method", "CASH"));
        send(sale.customer(), "/returns/" + id + "/dispute", Map.of("note", "No he recibido ningun dinero"))
                .andExpect(jsonPath("$.status").value("DISPUTED"));

        mvc.perform(get("/api/v1/support/tickets").header("Authorization", sale.customer().bearer()))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].category").value("PAYMENT"));
        assertThat(debt(sale.shop().owner())).isEqualTo(2000);
        mvc.perform(get("/api/v1/merchant/returns?open=true").header("Authorization", sale.shop().owner().bearer()))
                .andExpect(jsonPath("$.total").value(1));

        // El dinero llega despues del reclamo
        send(sale.customer(), "/returns/" + id + "/confirm", Map.of())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertThat(debt(sale.shop().owner())).isZero();
    }

    @Test
    void anAcceptedReturnNeverPaidCanBeReportedAfterTheDeadline() throws Exception {
        Sale sale = delivered("OTHER");
        String id = requested(sale, 1);
        send(sale.shop().owner(), "/merchant/returns/" + id + "/accept", Map.of());
        Map<String, String> note = Map.of("note", "Acepto pero nunca devolvio el dinero");
        send(sale.customer(), "/returns/" + id + "/dispute", note)
                .andExpect(jsonPath("$.code").value("REFUND_NOT_DUE"));

        clock.advance(ReturnService.REFUND_WINDOW.plusMinutes(1));
        Account later = account(login(sale.customer().email(), PASSWORD, "despues"));

        send(later, "/returns/" + id + "/dispute", note).andExpect(jsonPath("$.status").value("DISPUTED"));
    }
}

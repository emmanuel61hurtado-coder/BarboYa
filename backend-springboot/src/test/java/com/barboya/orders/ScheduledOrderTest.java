package com.barboya.orders;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ScheduledOrderTest extends CommerceFixtures {

    @Autowired private OrderExpiryService expiry;

    private Shop scheduler(String name) throws Exception {
        Shop shop = openShop(name + " " + UUID.randomUUID());
        var data = businessData(name + " " + UUID.randomUUID());
        data.put("scheduledOrders", true);
        saveBusiness(shop.owner(), data).andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledOrders").value(true));
        return shop;
    }

    private Instant in(Duration ahead) {
        return clock.instant().plus(ahead).truncatedTo(ChronoUnit.SECONDS);
    }

    private ResultActions order(Shop shop, Account customer, UUID product, Instant when) throws Exception {
        Map<String, Object> data = orderData(shop, product, 1, "PICKUP", 6000);
        data.put("scheduledFor", when.toString());
        return place(customer, data);
    }

    private ResultActions store(Account customer, Shop shop) throws Exception {
        return mvc.perform(get("/api/v1/catalog/businesses/" + shop.businessId())
                .header("Authorization", customer.bearer()));
    }

    @Test
    void onlyShopsThatOfferItReceiveScheduledOrdersWithinTheAllowedWindow() throws Exception {
        Shop plain = openShop("Sin programar " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        UUID other = addProduct(plain, "Torta", 6000, null);
        order(plain, customer, other, in(Duration.ofHours(3)))
                .andExpect(jsonPath("$.code").value("SCHEDULING_UNAVAILABLE"));
        store(customer, plain).andExpect(jsonPath("$.business.acceptsScheduled").value(false));

        Shop shop = scheduler("Programa");
        UUID product = addProduct(shop, "Torta", 6000, 5);
        store(customer, shop).andExpect(jsonPath("$.business.acceptsScheduled").value(true));
        // El plazo del comercio es de 60 minutos
        order(shop, customer, product, in(Duration.ofMinutes(30)))
                .andExpect(jsonPath("$.code").value("INVALID_SCHEDULE"));
        order(shop, customer, product, in(Duration.ofDays(8)))
                .andExpect(jsonPath("$.code").value("INVALID_SCHEDULE"));

        Instant when = in(Duration.ofHours(5));
        JsonNode placed = body(order(shop, customer, product, when).andExpect(status().isCreated()).andReturn());
        assertThat(Instant.parse(placed.get("scheduledFor").asText())).isEqualTo(when);
        assertThat(Instant.parse(placed.get("deliverBy").asText())).isEqualTo(when);
        // Puede responder hasta una hora antes de la entrega
        assertThat(Instant.parse(placed.get("respondBy").asText())).isEqualTo(when.minus(Duration.ofHours(1)));
    }

    @Test
    void itExpiresOnlyWhenThereIsNoLongerTimeToPrepareIt() throws Exception {
        Shop shop = scheduler("Vence");
        UUID product = addProduct(shop, "Torta", 6000, 5);
        Account customer = register(Role.CUSTOMER);
        UUID id = UUID.fromString(body(order(shop, customer, product, in(Duration.ofHours(5)))
                .andReturn()).get("id").asText());

        clock.advance(Duration.ofHours(3));
        assertThat(expiry.expire(id)).isFalse();
        assertThat(expiry.overdue()).doesNotContain(id);

        clock.advance(Duration.ofHours(1).plusMinutes(1));
        assertThat(expiry.overdue()).contains(id);
        assertThat(expiry.expire(id)).isTrue();
    }

    @Test
    void aClosedShopCanBeOrderedForAnHourWhenItIsOpen() throws Exception {
        Shop shop = scheduler("Cerrado");
        UUID product = addProduct(shop, "Torta", 6000, null);
        Account customer = register(Role.CUSTOMER);
        // Abre solo durante dos horas, a partir de dentro de cuatro
        var start = clock.instant().plus(Duration.ofHours(4)).atZone(com.barboya.common.Colombia.ZONE);
        var format = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
        mvc.perform(put("/api/v1/merchant/business/hours").header("Authorization", shop.owner().bearer())
                .contentType("application/json").content(json.writeValueAsString(Map.of("hours", List.of(Map.of(
                        "day", start.getDayOfWeek().getValue(), "opens", start.format(format),
                        "closes", start.plusHours(2).format(format)))))))
                .andExpect(status().isOk());

        store(customer, shop).andExpect(jsonPath("$.business.open").value(false))
                .andExpect(jsonPath("$.business.acceptsScheduled").value(true));
        place(customer, orderData(shop, product, 1, "PICKUP", 6000))
                .andExpect(jsonPath("$.code").value("OUTSIDE_HOURS"));
        order(shop, customer, product, in(Duration.ofHours(3)))
                .andExpect(jsonPath("$.code").value("OUTSIDE_HOURS"));
        order(shop, customer, product, in(Duration.ofHours(5))).andExpect(status().isCreated());

        setAccepting(shop.owner(), false);
        order(shop, customer, product, in(Duration.ofHours(5)))
                .andExpect(jsonPath("$.code").value("BUSINESS_CLOSED"));
    }
}

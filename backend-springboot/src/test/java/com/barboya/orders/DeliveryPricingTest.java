package com.barboya.orders;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeliveryPricingTest extends CommerceFixtures {

    private static final ZoneId COLOMBIA = ZoneId.of("America/Bogota");

    @Autowired private JdbcTemplate jdbc;

    /** Las reglas son globales: las demas pruebas esperan que esten apagadas. */
    @AfterEach
    void switchOff() {
        jdbc.update("update delivery_surcharges set night_percent = 0, demand_percent = 0, weather_percent = 0, "
                + "weather_until = null, demand_min_waiting = 3");
    }

    private Shop courierShop() throws Exception {
        Shop shop = openShop("Tarifa " + UUID.randomUUID());
        Map<String, Object> data = new HashMap<>(businessData("Tarifa " + UUID.randomUUID()));
        data.put("courierDeliveryEnabled", true);
        data.put("latitude", 5.9333);
        data.put("longitude", -73.6167);
        saveBusiness(shop.owner(), data).andExpect(status().isOk());
        return shop;
    }

    private ResultActions change(Account admin, int night, int from, int to, int demand, int weather, int hours)
            throws Exception {
        return mvc.perform(put("/api/v1/admin/pricing").header("Authorization", admin.bearer())
                .contentType("application/json").content(json.writeValueAsString(Map.of(
                        "nightPercent", night, "nightFrom", from, "nightTo", to, "demandPercent", demand,
                        "demandMinWaiting", 1, "weatherPercent", weather, "weatherHours", hours))));
    }

    /** A cero kilometros: tarifa base de $3.000. */
    private ResultActions quote(Account account, Shop shop, String extra) throws Exception {
        return mvc.perform(get("/api/v1/catalog/businesses/" + shop.businessId()
                + "/delivery-quote?lat=5.9333&lng=-73.6167" + extra).header("Authorization", account.bearer()));
    }

    @Test
    void withoutRulesTheFeeIsTheNormalOne() throws Exception {
        Shop shop = courierShop();
        quote(register(Role.CUSTOMER), shop, "").andExpect(jsonPath("$.feeCop").value(3000))
                .andExpect(jsonPath("$.surcharges.length()").value(0));
    }

    @Test
    void surchargesAddUpAreShownAndNeverPassTheCap() throws Exception {
        Shop shop = courierShop();
        Account admin = accountWithRole(Role.ADMIN);
        Account customer = register(Role.CUSTOMER);
        // Todo el dia menos una hora cuenta como noche
        change(admin, 50, 0, 23, 0, 40, 2).andExpect(status().isOk());
        clock.advance(Duration.between(clock.instant(),
                LocalDate.now(COLOMBIA).plusDays(1).atTime(10, 0).atZone(COLOMBIA).toInstant()));
        Account later = account(login(customer.email(), PASSWORD, "despues"));
        Account boss = account(login(admin.email(), PASSWORD, "despues"));
        change(boss, 50, 0, 23, 0, 40, 2);

        quote(later, shop, "").andExpect(jsonPath("$.baseCop").value(3000))
                .andExpect(jsonPath("$.surcharges.length()").value(2))
                .andExpect(jsonPath("$.feeCop").value(4800));

        clock.advance(Duration.ofHours(3));
        Account muchLater = account(login(customer.email(), PASSWORD, "mas tarde"));
        quote(muchLater, shop, "").andExpect(jsonPath("$.surcharges.length()").value(1))
                .andExpect(jsonPath("$.surcharges[0].reason").value("NIGHT"))
                .andExpect(jsonPath("$.feeCop").value(4500));
        // Un pedido programado se cobra segun su hora, no segun la de ahora
        Instant evening = LocalDate.now(COLOMBIA).plusDays(2).atTime(23, 30).atZone(COLOMBIA).toInstant();
        quote(muchLater, shop, "&at=" + evening).andExpect(jsonPath("$.surcharges.length()").value(0))
                .andExpect(jsonPath("$.feeCop").value(3000));
    }

    @Test
    void aPriceThatChangedBeforeConfirmingIsRejected() throws Exception {
        Shop shop = courierShop();
        Account customer = register(Role.CUSTOMER);
        UUID product = addProduct(shop, "Plato", 8000, null);
        Map<String, Object> data = new HashMap<>(orderData(shop, product, 1, "COURIER", 11000));
        data.put("deliveryLatitude", 5.9333);
        data.put("deliveryLongitude", -73.6167);
        change(accountWithRole(Role.ADMIN), 0, 21, 5, 0, 20, 1);

        mvc.perform(postJson("/api/v1/orders", data).header("Authorization", customer.bearer())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(jsonPath("$.code").value("PRICE_CHANGED"));
        data.put("expectedTotalCop", 11600);
        mvc.perform(postJson("/api/v1/orders", data).header("Authorization", customer.bearer())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.deliveryFeeCop").value(3600));
    }

    @Test
    void onlyTheTeamChangesTheRulesAndItIsRecorded() throws Exception {
        Account admin = accountWithRole(Role.ADMIN);
        change(register(Role.CUSTOMER), 10, 21, 5, 0, 0, 0).andExpect(status().isForbidden());
        change(admin, 51, 21, 5, 0, 0, 0).andExpect(status().isBadRequest());
        change(admin, 10, 21, 5, 0, 0, 0).andExpect(jsonPath("$.nightPercent").value(10));
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "select count(*) from audit_events where action = 'PRICING_CHANGED' and actor_id = ?",
                Integer.class, admin.id())).isEqualTo(1);
    }
}

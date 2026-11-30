package com.barboya.reports;

import com.barboya.common.Colombia;
import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportTest extends CommerceFixtures {

    @Autowired private JdbcTemplate jdbc;

    /** Pedido entregado de verdad, movido despues a la fecha que la prueba necesita. */
    private void delivered(Shop shop, UUID product, int quantity, String at) throws Exception {
        JsonNode order = placed(register(Role.CUSTOMER),
                orderData(shop, product, quantity, "DELIVERY", 3000 + quantity * 10000));
        String id = order.get("id").asText();
        merchantAction(shop, id, "accept", Map.of("prepMinutes", 5));
        merchantAction(shop, id, "ready", Map.of());
        merchantAction(shop, id, "dispatch", Map.of());
        merchantAction(shop, id, "deliver", Map.of("pin", order.get("deliveryPin").asText()))
                .andExpect(status().isOk());
        Timestamp moment = Timestamp.from(ZonedDateTime.parse(at + "-05:00[America/Bogota]").toInstant());
        jdbc.update("update orders set created_at = ?, delivered_at = ? where id = ?", moment, moment,
                UUID.fromString(id));
    }

    private ResultActions read(Account who, String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", who.bearer()));
    }

    @Test
    void aShopSeesOnlyItsSalesByColombianDay() throws Exception {
        Shop shop = openShop("Reporte " + UUID.randomUUID());
        var data = businessData("Reporte con domicilio " + UUID.randomUUID());
        saveBusiness(shop.owner(), data);
        UUID soup = addProduct(shop, "Sopa", 10000, null);
        delivered(shop, soup, 2, "2026-05-01T00:05:00");
        delivered(shop, soup, 1, "2026-05-02T23:55:00");
        // Fuera del periodo
        delivered(shop, soup, 4, "2026-05-03T00:00:00");
        Shop other = openShop("Otro " + UUID.randomUUID());
        delivered(other, addProduct(other, "Otro", 10000, null), 1, "2026-05-01T12:00:00");

        String url = "/api/v1/merchant/reports?from=2026-05-01&to=2026-05-02";
        read(shop.owner(), url)
                .andExpect(jsonPath("$.delivered").value(2))
                .andExpect(jsonPath("$.productsCop").value(30000))
                .andExpect(jsonPath("$.ownDeliveryCop").value(6000))
                // 10 % de los productos
                .andExpect(jsonPath("$.commissionCop").value(3000))
                .andExpect(jsonPath("$.netCop").value(33000))
                .andExpect(jsonPath("$.days.length()").value(2))
                .andExpect(jsonPath("$.days[0].salesCop").value(23000))
                .andExpect(jsonPath("$.days[1].orders").value(1))
                .andExpect(jsonPath("$.topProducts.length()").value(1))
                .andExpect(jsonPath("$.topProducts[0].quantity").value(3));
        read(other.owner(), url).andExpect(jsonPath("$.delivered").value(1));
        read(register(Role.CUSTOMER), url).andExpect(status().isForbidden());
    }

    @Test
    void thePeriodIsLimited() throws Exception {
        Shop shop = openShop("Periodo " + UUID.randomUUID());
        read(shop.owner(), "/api/v1/merchant/reports?from=2026-01-01&to=2026-04-02").andExpect(status().isOk())
                .andExpect(jsonPath("$.days.length()").value(92));
        for (String range : new String[]{"from=2026-01-01&to=2026-04-03", "from=2026-02-02&to=2026-02-01"}) {
            read(shop.owner(), "/api/v1/merchant/reports?" + range)
                    .andExpect(jsonPath("$.code").value("INVALID_PERIOD"));
        }
        read(shop.owner(), "/api/v1/merchant/reports?from=ayer&to=hoy").andExpect(status().isBadRequest());
    }

    @Test
    void thePlatformSummaryIsOnlyForStaff() throws Exception {
        Shop shop = openShop("Plataforma " + UUID.randomUUID());
        delivered(shop, addProduct(shop, "Plato", 10000, null), 1, "2026-06-10T10:00:00");
        Account admin = accountWithRole(Role.ADMIN);

        read(admin, "/api/v1/admin/reports?from=2026-06-10&to=2026-06-10")
                .andExpect(jsonPath("$.delivered").value(1))
                .andExpect(jsonPath("$.salesCop").value(13000))
                .andExpect(jsonPath("$.commissionCop").value(1000))
                .andExpect(jsonPath("$.shopsWithSales").value(1))
                .andExpect(jsonPath("$.ordersByStatus.DELIVERED").value(1));
        LocalDate today = Colombia.today(clock);
        JsonNode now = body(read(admin, "/api/v1/admin/reports?from=" + today + "&to=" + today).andReturn());
        assertThat(now.get("newAccounts").asInt()).isPositive();
        assertThat(now.get("openTickets").asInt()).isGreaterThanOrEqualTo(now.get("overdueTickets").asInt());
        read(shop.owner(), "/api/v1/admin/reports?from=2026-06-10&to=2026-06-10").andExpect(status().isForbidden());
    }
}

package com.barboya.orders;

import com.barboya.common.Colombia;
import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.test.web.servlet.ResultActions;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reporte de servicio, reglas de asignacion y revision de decisiones. */
class CourierActivityTest extends CommerceFixtures {

    @Autowired private JdbcTemplate jdbc;

    private ResultActions read(Account who, String url) throws Exception {
        return mvc.perform(get(url).header("Authorization", who.bearer()));
    }

    /** Pedido de prueba ya terminado, con su periodo de servicio en la fecha indicada. */
    private void served(Account courier, String start, int minutes, String outcome) throws Exception {
        Shop shop = openShop("Servicio " + UUID.randomUUID());
        UUID product = addProduct(shop, "Plato", 10000, null);
        UUID order = UUID.fromString(placed(register(Role.CUSTOMER),
                orderData(shop, product, 1, "PICKUP", 10000)).get("id").asText());
        // Una entrega con domiciliario: tarifa 5.000 y comision 500
        jdbc.update("update orders set delivery_fee_cop = 5000, courier_commission_cop = 500, "
                + "total_cop = subtotal_cop + 5000, status = 'DELIVERED' where id = ?", order);
        Instant from = ZonedDateTime.parse(start + "-05:00[America/Bogota]").toInstant();
        jdbc.update("insert into courier_service_periods values (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), courier.id(),
                order, Timestamp.from(from), Timestamp.from(from.plusSeconds(minutes * 60L)), outcome);
    }

    @Test
    void theMonthlyReportUsesColombianDays() throws Exception {
        Account courier = register(Role.COURIER);
        served(courier, "2026-03-01T00:10:00", 25, "DELIVERED");
        served(courier, "2026-03-31T23:50:00", 30, "DELIVERED");
        served(courier, "2026-03-31T08:00:00", 5, "RELEASED");
        // Ya es abril en Colombia
        served(courier, "2026-04-01T00:00:00", 40, "DELIVERED");

        read(courier, "/api/v1/courier/service-report?month=2026-03")
                .andExpect(jsonPath("$.minutes").value(60))
                .andExpect(jsonPath("$.services").value(3))
                .andExpect(jsonPath("$.delivered").value(2))
                .andExpect(jsonPath("$.netEarningsCop").value(9000))
                .andExpect(jsonPath("$.days.length()").value(2))
                .andExpect(jsonPath("$.days[1].date").value("2026-03-31"))
                .andExpect(jsonPath("$.days[1].minutes").value(35));
        read(register(Role.COURIER), "/api/v1/courier/service-report?month=2026-03")
                .andExpect(jsonPath("$.services").value(0));
        read(courier, "/api/v1/courier/service-report?month=marzo").andExpect(status().isBadRequest());
        read(register(Role.CUSTOMER), "/api/v1/courier/service-report?month=2026-03")
                .andExpect(status().isForbidden());

        Account admin = accountWithRole(Role.ADMIN);
        JsonNode quarter = body(read(admin, "/api/v1/admin/couriers/activity?year=2026&quarter=1").andReturn());
        assertThat(quarter.get("couriers").findValuesAsText("courierId")).contains(courier.id().toString());
        assertThat(quarter.get("activeCouriers").asInt()).isEqualTo(quarter.get("couriers").size());
        read(admin, "/api/v1/admin/couriers/activity?year=2026&quarter=5").andExpect(status().isBadRequest());
        read(courier, "/api/v1/admin/couriers/activity?year=2026&quarter=1").andExpect(status().isForbidden());
        for (String statement : new String[]{
                "update courier_service_periods set ended_at = ended_at + interval '1 hour'",
                "delete from courier_service_periods", "truncate courier_service_periods"}) {
            assertThatThrownBy(() -> jdbc.execute(statement)).isInstanceOf(DataAccessException.class);
        }
    }

    @Test
    void theCourierCanReadTheRulesThatDecideAboutThem() throws Exception {
        read(register(Role.COURIER), "/api/v1/courier/rules")
                .andExpect(jsonPath("$.pickupRadiusKm").value(5.0))
                .andExpect(jsonPath("$.bicycleMaxKm").value(4.0))
                .andExpect(jsonPath("$.commissionBps").value(1000))
                .andExpect(jsonPath("$.debtLimitCop").value(50000))
                .andExpect(jsonPath("$.locationMaxAgeSeconds").value(120))
                .andExpect(jsonPath("$.maxCodeAttempts").value(5));
        assertThat(YearMonth.now(Colombia.ZONE)).isNotNull();
    }

    @Test
    void aSuspensionComesWithItsReasonAndHowToAskForAReview() throws Exception {
        Account courier = register(Role.COURIER);
        Account admin = accountWithRole(Role.ADMIN);

        mvc.perform(patch("/api/v1/admin/users/" + courier.id() + "/status")
                        .header("Authorization", admin.bearer()).contentType("application/json")
                        .content("{\"status\":\"SUSPENDED\",\"reason\":\"Documento inconsistente\"}"))
                .andExpect(status().isOk());

        assertThat(mailsTo(courier.email()))
                .extracting(SimpleMailMessage::getSubject).contains("Tu cuenta de BarboYa fue suspendida");
        assertThat(mailsTo(courier.email()).getLast().getText())
                .contains("Documento inconsistente", "una persona revise");
    }

    @Test
    void aReviewOfADecisionCanBeRequested() throws Exception {
        mvc.perform(postJson("/api/v1/support/tickets", Map.of(
                        "category", "DECISION_REVIEW", "subject", "No me llegan ofertas",
                        "message", "Pido que una persona revise mi cuenta"))
                        .header("Authorization", register(Role.COURIER).bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticket.category").value("DECISION_REVIEW"))
                .andExpect(jsonPath("$.ticket.dueAt").exists());
    }
}

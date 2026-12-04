package com.barboya.safety;

import com.barboya.support.IntegrationTest;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
        "barboya.safety.public-url=https://app.barboya.test/",
        // Para que el correo cuente como configurado; el envio esta sustituido
        "spring.mail.host=correo.barboya.test",
        "barboya.mail.from=no-responder@barboya.test"})
class SafetyTest extends IntegrationTest {

    @Autowired private SafetyService safety;
    @Autowired private JdbcTemplate jdbc;

    private ResultActions send(Account account, String path, Object body) throws Exception {
        return mvc.perform(postJson("/api/v1" + path, body).header("Authorization", account.bearer()));
    }

    private ResultActions read(Account account, String path) throws Exception {
        return mvc.perform(get("/api/v1" + path).header("Authorization", account.bearer()));
    }

    private Map<String, Object> contact(String phone, String email) {
        Map<String, Object> data = new HashMap<>(Map.of("name", "Marta", "phone", phone, "consent", true));
        data.put("email", email);
        return data;
    }

    private String start(Account account) throws Exception {
        JsonNode alert = body(send(account, "/safety/alert",
                Map.of("latitude", 5.9333, "longitude", -73.6153, "accuracyM", 12))
                .andExpect(status().isOk()).andReturn());
        return alert.get("shareToken").asText();
    }

    private ResultActions shared(String token) throws Exception {
        return mvc.perform(get("/api/v1/sos/shared").header("X-Sos-Token", token));
    }

    private ResultActions asContact(String token, String action) throws Exception {
        return mvc.perform(post("/api/v1/sos/shared/" + action).header("X-Sos-Token", token));
    }

    private ResultActions move(Account account, double latitude) throws Exception {
        return mvc.perform(put("/api/v1/safety/alert/location").header("Authorization", account.bearer())
                .contentType("application/json")
                .content("{\"latitude\":" + latitude + ",\"longitude\":-73.6}"));
    }

    @Test
    void contactsNeedConsentAreLimitedAndPrivate() throws Exception {
        Account person = register(Role.CUSTOMER);
        Map<String, Object> noConsent = contact("3001110001", null);
        noConsent.put("consent", false);
        send(person, "/safety/contacts", noConsent).andExpect(status().isBadRequest());
        send(person, "/safety/contacts", contact(person.phone(), null))
                .andExpect(jsonPath("$.code").value("OWN_PHONE"));
        String id = body(send(person, "/safety/contacts", contact("300 111 0001", "Marta@Correo.test"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("+573001110001"))
                .andExpect(jsonPath("$.email").value("marta@correo.test")).andReturn()).get("id").asText();
        send(person, "/safety/contacts", contact("3001110001", null))
                .andExpect(jsonPath("$.code").value("CONTACT_EXISTS"));
        send(person, "/safety/contacts", contact("3001110002", ""));
        send(person, "/safety/contacts", contact("3001110003", null));
        send(person, "/safety/contacts", contact("3001110004", null))
                .andExpect(jsonPath("$.code").value("TOO_MANY_CONTACTS"));

        Account other = register(Role.CUSTOMER);
        read(other, "/safety/contacts").andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete("/api/v1/safety/contacts/" + id).header("Authorization", other.bearer()))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/safety/contacts/" + id).header("Authorization", person.bearer()))
                .andExpect(status().isNoContent());
    }

    @Test
    void theNumbersToCallAreTheNationalLineAndThePolice() throws Exception {
        read(register(Role.COURIER), "/safety/numbers")
                .andExpect(jsonPath("$.emergency").value("123"))
                .andExpect(jsonPath("$.policePhones[0]").value("3153381330"));
    }

    @Test
    void theLinkShowsTheLivePositionUntilThePersonIsSafe() throws Exception {
        Account person = register(Role.CUSTOMER);
        send(person, "/safety/contacts", contact("3002220001", "amiga@correo.test"));

        String token = start(person);

        assertThat(start(person)).isEqualTo(token);
        shared(token).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.name").value("Persona de Prueba"))
                .andExpect(jsonPath("$.location.latitude").value(5.9333));
        assertThat(mailsTo("amiga@correo.test")).singleElement()
                .satisfies(m -> assertThat(m.getText()).contains("https://app.barboya.test/sos#" + token, "123"));
        move(person, 5.95).andExpect(status().isNoContent());
        shared(token).andExpect(jsonPath("$.location.latitude").value(5.95));

        mvc.perform(post("/api/v1/safety/alert/end").header("Authorization", person.bearer()))
                .andExpect(status().isNoContent());

        shared(token).andExpect(jsonPath("$.status").value("SAFE"))
                .andExpect(jsonPath("$.location").doesNotExist())
                .andExpect(jsonPath("$.phone").doesNotExist());
        move(person, 5.96).andExpect(jsonPath("$.code").value("NO_ACTIVE_ALERT"));
        asContact(token, "acknowledge").andExpect(jsonPath("$.code").value("ALERT_CLOSED"));
        read(person, "/safety/alert").andExpect(jsonPath("$.active").doesNotExist())
                .andExpect(jsonPath("$.closed.endedBy").value("USER"));
    }

    @Test
    void aContactCanSayTheyAreComingAndThenThatItWasAttended() throws Exception {
        Account person = register(Role.CUSTOMER);
        String token = start(person);

        asContact(token, "acknowledge").andExpect(status().isNoContent());
        shared(token).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.acknowledged").value(true));
        read(person, "/notifications").andExpect(jsonPath("$.items[0].url").value("/emergencia"));

        asContact(token, "attended").andExpect(status().isNoContent());

        read(person, "/safety/alert").andExpect(jsonPath("$.closed.status").value("ATTENDED"))
                .andExpect(jsonPath("$.closed.endedBy").value("CONTACT"));
    }

    @Test
    void aMadeUpLinkShowsNothing() throws Exception {
        String token = start(register(Role.CUSTOMER));
        String other = start(register(Role.CUSTOMER));
        // El identificador de una alerta con la firma de otra
        String forged = token.substring(0, token.indexOf('.')) + other.substring(other.indexOf('.'));

        for (String bad : new String[]{forged, "abc", "a.b", token + "0", ""}) {
            shared(bad).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("LINK_NOT_FOUND"));
            asContact(bad, "attended").andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/v1/sos/shared")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/safety/alert")).andExpect(status().isUnauthorized());
    }

    @Test
    void theTeamSeesActiveAlertsAndClosesThemWithANote() throws Exception {
        Account person = register(Role.CUSTOMER);
        send(person, "/safety/contacts", contact("3003330001", null));
        Account admin = accountWithRole(Role.ADMIN);
        start(person);
        String id = jdbc.queryForObject("select id::text from sos_alerts where user_id = ?", String.class,
                person.id());

        read(person, "/admin/sos").andExpect(status().isForbidden());
        read(admin, "/notifications").andExpect(jsonPath("$.items[0].url").value("/admin/sos"));
        for (int i = 0; i < 2; i++) {
            read(admin, "/admin/sos")
                    .andExpect(jsonPath("$[?(@.id == '" + id + "')].contacts[0].name").value("Marta"));
        }
        assertThat(jdbc.queryForObject("select count(*) from audit_events where action = 'SOS_VIEWED' "
                + "and actor_id = ? and target_id = ?", Integer.class, admin.id(), person.id())).isEqualTo(1);
        send(admin, "/admin/sos/" + id + "/attend", Map.of("note", "corta")).andExpect(status().isBadRequest());
        send(admin, "/admin/sos/" + id + "/attend", Map.of("note", "Se llamo y la policia la acompaño"))
                .andExpect(status().isNoContent());
        send(admin, "/admin/sos/" + id + "/attend", Map.of("note", "Segunda vez sobre la misma"))
                .andExpect(jsonPath("$.code").value("ALERT_CLOSED"));
        read(person, "/safety/alert").andExpect(jsonPath("$.closed.endedBy").value("STAFF"));
    }

    @Test
    void anAlertDoesNotShareForeverAndOldPositionsAreErased() throws Exception {
        Account person = register(Role.CUSTOMER);
        String token = start(person);

        clock.advance(Duration.ofHours(25));
        safety.expire();

        shared(token).andExpect(jsonPath("$.status").value("EXPIRED"))
                .andExpect(jsonPath("$.location").doesNotExist());
        clock.advance(SafetyService.LOCATION_RETENTION.plusDays(1));
        safety.expire();
        shared(token).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(latitude) from sos_alerts where user_id = ?", Integer.class,
                person.id())).isZero();
    }

    @Test
    void deletingTheAccountEndsTheAlertAndForgetsContacts() throws Exception {
        Account person = register(Role.CUSTOMER);
        send(person, "/safety/contacts", contact("3004440001", null));
        String token = start(person);

        send(person, "/account/delete", Map.of("password", PASSWORD)).andExpect(status().isNoContent());

        shared(token).andExpect(jsonPath("$.status").value("SAFE")).andExpect(jsonPath("$.location").doesNotExist());
        assertThat(jdbc.queryForObject("select count(*) from emergency_contacts where user_id = ?", Integer.class,
                person.id())).isZero();
        assertThat(jdbc.queryForObject("select count(latitude) from sos_alerts where user_id = ?", Integer.class,
                person.id())).isZero();
    }
}

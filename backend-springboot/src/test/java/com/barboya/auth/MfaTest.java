package com.barboya.auth;

import com.barboya.support.IntegrationTest;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MfaTest extends IntegrationTest {

    @Autowired private JdbcTemplate jdbc;

    private record Enabled(Account account, byte[] secret, List<String> recovery) {
    }

    private static byte[] decode(String base32) {
        byte[] bytes = new byte[base32.length() * 5 / 8];
        int buffer = 0;
        int bits = 0;
        int index = 0;
        for (char c : base32.toCharArray()) {
            buffer = (buffer << 5) | "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(c);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                bytes[index++] = (byte) (buffer >> bits);
            }
        }
        return bytes;
    }

    private String codeNow(byte[] secret) {
        return Totp.code(secret, clock.instant().getEpochSecond() / Totp.STEP_SECONDS);
    }

    private ResultActions send(Account account, String path, Map<String, ?> body) throws Exception {
        return mvc.perform(postJson("/api/v1" + path, body).header("Authorization", account.bearer()));
    }

    private ResultActions signIn(Account account, String code) throws Exception {
        Map<String, String> body = new HashMap<>(Map.of("identifier", account.email(), "password", PASSWORD));
        if (code != null) {
            body.put("code", code);
        }
        return mvc.perform(postJson("/api/v1/auth/login", body));
    }

    private Enabled enable(Account account) throws Exception {
        JsonNode setup = body(send(account, "/auth/mfa/setup", Map.of("password", PASSWORD))
                .andExpect(status().isOk()).andReturn());
        byte[] secret = decode(setup.get("secret").asText());
        assertThat(setup.get("uri").asText()).startsWith("otpauth://totp/BarboYa:")
                .contains(setup.get("secret").asText());
        JsonNode codes = body(send(account, "/auth/mfa/enable", Map.of("code", codeNow(secret)))
                .andExpect(status().isOk()).andReturn()).get("codes");
        List<String> recovery = new ArrayList<>();
        codes.forEach(c -> recovery.add(c.asText()));
        // El codigo recien usado no sirve otra vez
        clock.advance(Duration.ofSeconds(Totp.STEP_SECONDS));
        return new Enabled(account, secret, recovery);
    }

    @Test
    void theCodesFollowTheStandard() {
        byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
        // Vectores de la RFC 6238, ultimos seis digitos
        assertThat(Totp.code(secret, 59 / 30)).isEqualTo("287082");
        assertThat(Totp.code(secret, 1111111109L / 30)).isEqualTo("081804");
        assertThat(Totp.code(secret, 20000000000L / 30)).isEqualTo("353130");
        assertThat(Totp.base32(secret)).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
    }

    @Test
    void onceEnabledSigningInNeedsAFreshCode() throws Exception {
        Enabled mfa = enable(register(Role.CUSTOMER));
        assertThat(mfa.recovery()).hasSize(10).doesNotHaveDuplicates()
                .allMatch(c -> c.matches("^[A-Z2-7]{4}(-[A-Z2-7]{4}){3}$"));
        String stored = jdbc.queryForObject("select mfa_secret from users where id = ?", String.class,
                mfa.account().id());
        assertThat(stored).doesNotContain(Totp.base32(mfa.secret()));
        assertThat(jdbc.queryForList("select * from mfa_recovery_codes").toString())
                .doesNotContain(mfa.recovery().getFirst());

        signIn(mfa.account(), null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
        signIn(mfa.account(), "000000").andExpect(jsonPath("$.code").value("MFA_INVALID"));
        String code = codeNow(mfa.secret());
        signIn(mfa.account(), code).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mfaEnabled").value(true));
        signIn(mfa.account(), code).andExpect(jsonPath("$.code").value("MFA_INVALID"));
    }

    @Test
    void aRecoveryCodeWorksOnlyOnce() throws Exception {
        Enabled mfa = enable(register(Role.CUSTOMER));
        String typed = mfa.recovery().getFirst().toLowerCase().replace("-", " ");

        signIn(mfa.account(), typed).andExpect(status().isOk());
        signIn(mfa.account(), typed).andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/auth/mfa").header("Authorization", mfa.account().bearer()))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.recoveryCodesLeft").value(9));
        assertThat(mailsTo(mfa.account().email()))
                .anyMatch(m -> m.getSubject().startsWith("Usaste un codigo de respaldo"));
    }

    @Test
    void guessingCodesLocksTheAccountEvenWithTheRightPassword() throws Exception {
        Enabled mfa = enable(register(Role.CUSTOMER));

        for (int i = 0; i < 5; i++) {
            signIn(mfa.account(), "000000").andExpect(status().isUnauthorized());
        }

        signIn(mfa.account(), codeNow(mfa.secret())).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        send(mfa.account(), "/auth/mfa/disable", Map.of("code", codeNow(mfa.secret())))
                .andExpect(jsonPath("$.code").value("MFA_LOCKED"));
    }

    @Test
    void confirmingThePasswordDoesNotGiveMoreGuesses() throws Exception {
        Enabled mfa = enable(register(Role.CUSTOMER));
        for (int i = 0; i < 5; i++) {
            send(mfa.account(), "/auth/mfa/disable", Map.of("code", "000000"))
                    .andExpect(jsonPath("$.code").value("MFA_INVALID"));
            // Cualquier accion que pida la contrasena
            send(mfa.account(), "/auth/mfa/setup", Map.of("password", PASSWORD));
        }

        send(mfa.account(), "/auth/mfa/disable", Map.of("code", codeNow(mfa.secret())))
                .andExpect(jsonPath("$.code").value("MFA_LOCKED"));
    }

    @Test
    void activationNeedsThePasswordAndACorrectCode() throws Exception {
        Account account = register(Role.CUSTOMER);
        send(account, "/auth/mfa/setup", Map.of("password", "Equivocada123"))
                .andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
        send(account, "/auth/mfa/enable", Map.of("code", "123456"))
                .andExpect(jsonPath("$.code").value("MFA_NOT_PENDING"));
        send(account, "/auth/mfa/setup", Map.of("password", PASSWORD)).andExpect(status().isOk());
        send(account, "/auth/mfa/enable", Map.of("code", "abc")).andExpect(jsonPath("$.code").value("MFA_INVALID"));
        signIn(account, null).andExpect(status().isOk());
    }

    @Test
    void enablingClosesOtherSessionsAndItCanBeTurnedOff() throws Exception {
        Account first = register(Role.CUSTOMER);
        Account other = account(login(first.email(), PASSWORD, "otro"));
        Enabled mfa = enable(first);
        assertThat(statusOfMe(other)).isEqualTo(401);
        assertThat(statusOfMe(first)).isEqualTo(200);

        JsonNode renewed = body(send(first, "/auth/mfa/recovery-codes", Map.of("code", codeNow(mfa.secret())))
                .andExpect(status().isOk()).andReturn());
        assertThat(renewed.get("codes")).hasSize(10);
        signIn(first, mfa.recovery().getFirst()).andExpect(status().isUnauthorized());

        send(first, "/auth/mfa/disable", Map.of("code", renewed.get("codes").get(0).asText()))
                .andExpect(status().isNoContent());
        signIn(first, null).andExpect(status().isOk());
    }

    @Test
    void onlyASuperadministratorCanResetSomeoneElse() throws Exception {
        Enabled mfa = enable(register(Role.CUSTOMER));
        Account admin = accountWithRole(Role.ADMIN);
        Account boss = accountWithRole(Role.SUPERADMIN);
        String path = "/admin/users/" + mfa.account().id() + "/mfa/reset";
        Map<String, String> reason = Map.of("reason", "Perdio el telefono, identidad confirmada");

        send(admin, path, reason).andExpect(status().isForbidden());
        send(boss, "/admin/users/" + boss.id() + "/mfa/reset", reason)
                .andExpect(jsonPath("$.code").value("OWN_ACCOUNT"));
        send(boss, path, reason).andExpect(status().isNoContent());

        assertThat(statusOfMe(mfa.account())).isEqualTo(401);
        signIn(mfa.account(), null).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from audit_events where action = 'MFA_RESET_BY_STAFF' "
                + "and target_id = ?", Integer.class, mfa.account().id())).isEqualTo(1);
    }

    @Test
    void deletingTheAccountRemovesTheSecondFactor() throws Exception {
        Enabled mfa = enable(register(Role.CUSTOMER));

        send(mfa.account(), "/account/delete", Map.of("password", PASSWORD)).andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("select count(*) from users where id = ? and mfa_secret is null",
                Integer.class, mfa.account().id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from mfa_recovery_codes where user_id = ?", Integer.class,
                mfa.account().id())).isZero();
    }
}

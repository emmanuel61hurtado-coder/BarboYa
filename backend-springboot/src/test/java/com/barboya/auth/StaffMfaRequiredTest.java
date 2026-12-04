package com.barboya.auth;

import com.barboya.support.IntegrationTest;
import com.barboya.users.Role;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "barboya.security.require-staff-mfa=true")
class StaffMfaRequiredTest extends IntegrationTest {

    @Test
    void staffWithoutASecondFactorCanOnlySetItUp() throws Exception {
        Account admin = accountWithRole(Role.ADMIN);

        mvc.perform(get("/api/v1/admin/users").header("Authorization", admin.bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("MFA_SETUP_REQUIRED"));
        mvc.perform(get("/api/v1/auth/mfa").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.setupRequired").value(true));
        mvc.perform(get("/api/v1/users/me").header("Authorization", admin.bearer())).andExpect(status().isOk());
        mvc.perform(postJson("/api/v1/auth/mfa/setup", Map.of("password", PASSWORD))
                .header("Authorization", admin.bearer())).andExpect(status().isOk());

        Account customer = register(Role.CUSTOMER);
        mvc.perform(get("/api/v1/orders").header("Authorization", customer.bearer())).andExpect(status().isOk());
    }
}

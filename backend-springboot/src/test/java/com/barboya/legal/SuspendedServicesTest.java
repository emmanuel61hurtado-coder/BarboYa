package com.barboya.legal;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Configuracion de fabrica: sin farmacias. BarboYa no ofrece transporte de pasajeros. */
@TestPropertySource(properties = "barboya.features.pharmacy=false")
class SuspendedServicesTest extends CommerceFixtures {

    @Test
    void thereIsNoPassengerDriverAccount() throws Exception {
        for (String role : new String[]{"MOTO_DRIVER", "CAR_DRIVER"}) {
            mvc.perform(postJson("/api/v1/auth/register", Map.of(
                            "fullName", "Persona de Prueba", "email", uniqueEmail(), "phone", uniquePhone(),
                            "password", PASSWORD, "role", role, "adult", true,
                            "termsVersion", LegalDocument.TERMS.version(),
                            "privacyVersion", LegalDocument.PRIVACY.version())))
                    .andExpect(status().isBadRequest());
        }
        register(Role.COURIER);
        mvc.perform(get("/api/v1/legal"))
                .andExpect(jsonPath("$.pharmacy").value(false));
    }

    @Test
    void noPharmacyCanBeRegistered() throws Exception {
        Account owner = register(Role.STORE);
        Map<String, Object> data = businessData("Drogueria de prueba");
        data.put("category", "PHARMACY");

        saveBusiness(owner, data).andExpect(jsonPath("$.code").value("CATEGORY_UNAVAILABLE"));
    }
}

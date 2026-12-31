package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@ActiveProfiles("nodb")
@AutoConfigureMockMvc
class VaultReconciliationApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exposesProbesAndMetrics() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("vault-reconciliation-service")));
    }

    @Test
    void rejectsAnonymousApiCalls() throws Exception {
        mockMvc.perform(post("/graphql").contentType("application/json").content("{\"query\":\"{__typename}\"}"))
                .andExpect(status().isUnauthorized());
    }

    /** A browser attaches cookies by itself, so such a request needs a CSRF token. */
    @Test
    void rejectsACookieRequestWithoutCsrfToken() throws Exception {
        mockMvc.perform(post("/graphql")
                        .cookie(new Cookie("session", "forged"))
                        .contentType("application/json")
                        .content("{\"query\":\"{__typename}\"}"))
                .andExpect(status().isForbidden());
    }
}

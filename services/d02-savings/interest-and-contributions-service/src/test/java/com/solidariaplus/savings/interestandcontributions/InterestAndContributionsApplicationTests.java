package com.solidariaplus.savings.interestandcontributions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"spring.grpc.server.port=0", "solidaria.contributions.inbound.enabled=false"})
@ActiveProfiles("nodb")
@AutoConfigureMockMvc
class InterestAndContributionsApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exposesProbesAndMetrics() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("interest-and-contributions-service")));
    }

    @Test
    void rejectsAnonymousApiCalls() throws Exception {
        mockMvc.perform(post("/graphql").contentType("application/json").content("{\"query\":\"{__typename}\"}"))
                .andExpect(status().is4xxClientError());
    }
}

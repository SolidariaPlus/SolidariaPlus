package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The GraphQL API with the token "subject.ROLE". */
@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
abstract class GraphQlApiTest extends KafkaIntegrationTest {

    static final String FIELDS = "sessionId status openingCash expectedCash countedCash difference stationId tellerSub";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper mapper;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private RevokedSessions revokedSessions;

    @BeforeEach
    void stubs() {
        when(jwtDecoder.decode(any())).thenAnswer(call -> {
            String[] parts = call.<String>getArgument(0).split("[.]");
            return Jwt.withTokenValue(call.getArgument(0))
                    .header("alg", "none")
                    .subject(parts[0])
                    .claim("roles", List.of(parts[1]))
                    .claim("sid", "session-" + parts[0])
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(600))
                    .build();
        });
    }

    JsonNode open(String teller, String count) throws Exception {
        return graphql(
                teller + ".TELLER",
                "mutation { openSession(stationId: \"ST-01\", count: [" + count + "]) { " + FIELDS + " } }");
    }

    JsonNode close(String teller, JsonNode session, String count, String justification) throws Exception {
        String reason = justification == null ? "" : ", justification: \"" + justification + "\"";
        return graphql(
                teller + ".TELLER",
                "mutation { closeSession(sessionId: \"" + id(session) + "\", count: [" + count + "]" + reason + ") { "
                        + FIELDS + " } }");
    }

    JsonNode current(String teller) throws Exception {
        return graphql(teller + ".TELLER", "{ currentSession { " + FIELDS + " } }")
                .path("data")
                .path("currentSession");
    }

    JsonNode graphql(String token, String query) throws Exception {
        var started = mockMvc.perform(post("/graphql")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(mapper.writeValueAsString(Map.of("query", query))))
                .andReturn();
        var finished = started.getRequest().isAsyncStarted()
                ? mockMvc.perform(asyncDispatch(started)).andReturn()
                : started;
        return mapper.readTree(finished.getResponse().getContentAsString());
    }

    static String code(JsonNode answer) {
        return answer.path("errors").path(0).path("extensions").path("code").asString();
    }

    static UUID id(JsonNode session) {
        return UUID.fromString(session.path("sessionId").asString());
    }

    long vaultBalance() {
        return jdbc.sql("SELECT balance_cents FROM vaults").query(Long.class).single();
    }
}

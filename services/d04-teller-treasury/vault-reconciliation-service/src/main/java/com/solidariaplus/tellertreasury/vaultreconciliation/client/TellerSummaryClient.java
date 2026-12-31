package com.solidariaplus.tellertreasury.vaultreconciliation.client;

import java.time.Duration;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** {@code sessionCashSummary} of MS-08, asked with the token of the teller. */
@Component
public class TellerSummaryClient {

    private static final Logger LOG = LoggerFactory.getLogger(TellerSummaryClient.class);
    private static final String QUERY = "query($id: UUID!) { sessionCashSummary(sessionId: $id) { net } }";

    private final RestClient http;
    private final JsonMapper mapper;

    public TellerSummaryClient(@Value("${solidaria.vault.teller-transactions.url}") String url, JsonMapper mapper) {
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(1));
        timeouts.setReadTimeout(Duration.ofSeconds(2));
        this.http = RestClient.builder().baseUrl(url).requestFactory(timeouts).build();
        this.mapper = mapper;
    }

    /** Cash moved in the session according to MS-08; empty when it cannot tell. */
    public OptionalLong netCash(UUID sessionId, String tellerToken) {
        try {
            String answer = http.post()
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tellerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(mapper.writeValueAsString(
                            Map.of("query", QUERY, "variables", Map.of("id", sessionId.toString()))))
                    .retrieve()
                    .body(String.class);
            JsonNode net = mapper.readTree(answer)
                    .path("data")
                    .path("sessionCashSummary")
                    .path("net");
            if (net.isIntegralNumber()) {
                return OptionalLong.of(net.asLong());
            }
            LOG.warn("MS-08 has no summary of session {}", sessionId);
        } catch (RestClientException | JacksonException | IllegalArgumentException e) {
            LOG.warn(
                    "MS-08 did not answer for session {}: {}",
                    sessionId,
                    e.getClass().getSimpleName());
        }
        return OptionalLong.empty();
    }
}

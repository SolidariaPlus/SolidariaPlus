package com.solidariaplus.tellertreasury.tellertransactions.adapter.config;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Service token of MS-17 (client credentials), cached until it is about to expire. */
@Component
@OutboundAdapter
public class M2mTokenProvider {

    private static final Duration REFRESH_MARGIN = Duration.ofSeconds(30);

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;
    private final String scope;
    private final JsonMapper mapper;
    private String token;
    private Instant expiresAt = Instant.EPOCH;

    public M2mTokenProvider(
            @Value("${solidaria.teller.m2m.token-uri}") String tokenUri,
            @Value("${solidaria.teller.m2m.client-id}") String clientId,
            @Value("${solidaria.teller.m2m.client-secret}") String clientSecret,
            @Value("${solidaria.teller.m2m.scope}") String scope,
            JsonMapper mapper) {
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.scope = scope;
        this.mapper = mapper;
    }

    public synchronized String token() {
        if (!expiresAt.minus(REFRESH_MARGIN).isAfter(Instant.now())) {
            refresh();
        }
        return token;
    }

    private void refresh() {
        String basic =
                Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create(tokenUri))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "grant_type=client_credentials&scope=" + URLEncoder.encode(scope, StandardCharsets.UTF_8)))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("The token endpoint answered " + response.statusCode());
            }
            var body = mapper.readTree(response.body());
            String value = body.path("access_token").asString("");
            long seconds = body.path("expires_in").asLong(0);
            if (value.isBlank() || seconds <= 0) {
                throw new IllegalStateException("The token response lacks access_token or expires_in");
            }
            token = value;
            expiresAt = Instant.now().plusSeconds(seconds);
        } catch (IOException e) {
            throw new IllegalStateException("The token endpoint is unreachable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while requesting the token", e);
        }
    }
}

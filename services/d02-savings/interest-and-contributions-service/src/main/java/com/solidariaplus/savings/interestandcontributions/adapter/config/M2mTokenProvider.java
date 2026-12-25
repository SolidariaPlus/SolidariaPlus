package com.solidariaplus.savings.interestandcontributions.adapter.config;

import com.rabbitmq.client.impl.CredentialsProvider;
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

/**
 * Access token of the machine-to-machine client of MS-17 (client credentials), cached until it is about to expire. It
 * authorizes the calls to MS-03 and is the password of the RabbitMQ connection.
 */
@Component
@PersistenceAdapter
public class M2mTokenProvider implements CredentialsProvider {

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
            @Value("${solidaria.contributions.m2m.token-uri}") String tokenUri,
            @Value("${solidaria.contributions.m2m.client-id}") String clientId,
            @Value("${solidaria.contributions.m2m.client-secret}") String clientSecret,
            @Value("${solidaria.security.grpc.m2m-scope}") String scope,
            JsonMapper mapper) {
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.scope = scope;
        this.mapper = mapper;
    }

    /** The broker identifies the client by the token, not by a user name. */
    @Override
    public String getUsername() {
        return "";
    }

    @Override
    public synchronized String getPassword() {
        if (!expiresAt.minus(REFRESH_MARGIN).isAfter(Instant.now())) {
            refresh();
        }
        return token;
    }

    @Override
    public synchronized Duration getTimeBeforeExpiration() {
        return Duration.between(Instant.now(), expiresAt);
    }

    @Override
    public synchronized void refresh() {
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

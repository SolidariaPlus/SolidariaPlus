package com.solidaria.savings.adapter.config;

import com.rabbitmq.client.impl.CredentialsProvider;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import tools.jackson.databind.json.JsonMapper;

/**
 * Credentials of the RabbitMQ OAuth 2.0 backend in QA and Production: the password of the connection is an access
 * token that MS-17 issues to the service client (client credentials). A token is requested when the connection is
 * opened and again once it is about to expire, so a reconnection never presents an expired one.
 */
public final class RabbitOAuth2CredentialsProvider implements CredentialsProvider {

    /** Margin before the expiry at which a new token is requested. */
    static final Duration REFRESH_MARGIN = Duration.ofSeconds(30);

    /** A token and the instant it stops being valid. */
    public record Token(String value, Instant expiresAt) {}

    /** Source of tokens; the HTTP one is {@link #clientCredentials}. */
    @FunctionalInterface
    public interface TokenSource {
        Token fetch() throws IOException;
    }

    private final TokenSource source;
    private final Clock clock;
    private Token current;

    public RabbitOAuth2CredentialsProvider(TokenSource source, Clock clock) {
        this.source = source;
        this.clock = clock;
    }

    /** The user name is not used by the backend, which identifies the client by the token. */
    @Override
    public String getUsername() {
        return "";
    }

    @Override
    public synchronized String getPassword() {
        if (current == null || !current.expiresAt().minus(REFRESH_MARGIN).isAfter(clock.instant())) {
            refresh();
        }
        return current.value();
    }

    @Override
    public synchronized Duration getTimeBeforeExpiration() {
        return current == null ? Duration.ZERO : Duration.between(clock.instant(), current.expiresAt());
    }

    @Override
    public synchronized void refresh() {
        try {
            current = source.fetch();
        } catch (IOException e) {
            throw new IllegalStateException("Could not obtain the RabbitMQ access token", e);
        }
    }

    /** Requests a token with the client credentials grant (RFC 6749, section 4.4). */
    public static TokenSource clientCredentials(
            String tokenUri, String clientId, String clientSecret, String scope, JsonMapper mapper, Clock clock) {
        HttpClient http =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        String basic =
                Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        return () -> {
            HttpRequest request = HttpRequest.newBuilder(URI.create(tokenUri))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Basic " + basic)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials&scope="
                            + java.net.URLEncoder.encode(scope, StandardCharsets.UTF_8)))
                    .build();
            HttpResponse<String> response;
            try {
                response = http.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while requesting the token", e);
            }
            if (response.statusCode() != 200) {
                throw new IOException("The token endpoint answered " + response.statusCode());
            }
            var body = mapper.readTree(response.body());
            String token = body.path("access_token").asString("");
            long seconds = body.path("expires_in").asLong(0);
            if (token.isBlank() || seconds <= 0) {
                throw new IOException("The token response lacks access_token or expires_in");
            }
            return new Token(token, clock.instant().plusSeconds(seconds));
        };
    }
}

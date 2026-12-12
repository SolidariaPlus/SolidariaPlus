package com.solidaria.savings.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RabbitOAuth2CredentialsProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-12T10:00:00Z");

    private static final class MutableClock extends Clock {
        private Instant now = NOW;

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void theTokenIsTheConnectionPasswordAndIsReusedUntilItIsAboutToExpire() {
        MutableClock clock = new MutableClock();
        AtomicInteger calls = new AtomicInteger();
        var provider = new RabbitOAuth2CredentialsProvider(
                () -> new RabbitOAuth2CredentialsProvider.Token(
                        "token-" + calls.incrementAndGet(), clock.instant().plusSeconds(600)),
                clock);

        assertThat(provider.getUsername()).isEmpty();
        assertThat(provider.getPassword()).isEqualTo("token-1");
        clock.advance(Duration.ofSeconds(500));
        assertThat(provider.getPassword()).isEqualTo("token-1");
        assertThat(provider.getTimeBeforeExpiration()).isEqualTo(Duration.ofSeconds(100));

        // Inside the safety margin a reconnection must not present a token that is about to expire
        clock.advance(Duration.ofSeconds(80));
        assertThat(provider.getPassword()).isEqualTo("token-2");
        assertThat(calls).hasValue(2);
    }

    @Test
    void aFailureToGetATokenIsReported() {
        var provider = new RabbitOAuth2CredentialsProvider(
                () -> {
                    throw new IOException("down");
                },
                new MutableClock());

        assertThatThrownBy(provider::getPassword).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void clientCredentialsAreSentToTheTokenEndpointOfMs17() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> form = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/auth/oauth2/token", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            form.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = "{\"access_token\":\"jwt-1\",\"token_type\":\"Bearer\",\"expires_in\":600}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String uri = "http://127.0.0.1:" + server.getAddress().getPort() + "/auth/oauth2/token";
            var source = RabbitOAuth2CredentialsProvider.clientCredentials(
                    uri,
                    "solidaria-services",
                    "s3cret",
                    "rabbitmq.read:solidaria/*",
                    JsonMapper.builder().build(),
                    Clock.fixed(NOW, ZoneOffset.UTC));

            var token = source.fetch();

            assertThat(token.value()).isEqualTo("jwt-1");
            assertThat(token.expiresAt()).isEqualTo(NOW.plusSeconds(600));
            assertThat(authorization.get()).startsWith("Basic ");
            assertThat(form.get()).contains("grant_type=client_credentials").contains("scope=rabbitmq.read");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void anErrorOrAnEmptyAnswerOfTheTokenEndpointIsAnIoFailure() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/denied", exchange -> {
            exchange.sendResponseHeaders(401, -1);
            exchange.close();
        });
        server.createContext("/empty", exchange -> {
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            var mapper = JsonMapper.builder().build();
            var denied = RabbitOAuth2CredentialsProvider.clientCredentials(
                    base + "/denied", "c", "s", "scope", mapper, Clock.systemUTC());
            var empty = RabbitOAuth2CredentialsProvider.clientCredentials(
                    base + "/empty", "c", "s", "scope", mapper, Clock.systemUTC());

            assertThatThrownBy(denied::fetch).isInstanceOf(IOException.class).hasMessageContaining("401");
            assertThatThrownBy(empty::fetch).isInstanceOf(IOException.class);
        } finally {
            server.stop(0);
        }
    }
}

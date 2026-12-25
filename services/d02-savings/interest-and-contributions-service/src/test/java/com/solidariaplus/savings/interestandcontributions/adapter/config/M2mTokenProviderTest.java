package com.solidariaplus.savings.interestandcontributions.adapter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class M2mTokenProviderTest {

    private final List<String> requests = new ArrayList<>();
    private String body = "{\"access_token\":\"abc\",\"expires_in\":600}";
    private int status = 200;
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/token", exchange -> {
            requests.add(exchange.getRequestHeaders().getFirst("Authorization") + " "
                    + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private M2mTokenProvider provider() {
        String uri = "http://localhost:" + server.getAddress().getPort() + "/token";
        return new M2mTokenProvider(
                uri,
                "client",
                "secret",
                "solidaria.internal",
                JsonMapper.builder().build());
    }

    @Test
    void asksOnceWithClientCredentialsAndReusesTheToken() {
        M2mTokenProvider provider = provider();

        assertThat(provider.getPassword()).isEqualTo("abc");
        assertThat(provider.getPassword()).isEqualTo("abc");
        assertThat(provider.getUsername()).isEmpty();
        assertThat(provider.getTimeBeforeExpiration().toSeconds()).isPositive();
        assertThat(requests)
                .containsExactly("Basic Y2xpZW50OnNlY3JldA== grant_type=client_credentials&scope=solidaria.internal");
    }

    @Test
    void failsOnAnErrorOrAnIncompleteAnswer() {
        body = "{}";
        assertThatThrownBy(() -> provider().getPassword()).hasMessageContaining("lacks");
        status = 401;
        assertThatThrownBy(() -> provider().getPassword()).hasMessageContaining("401");
    }
}

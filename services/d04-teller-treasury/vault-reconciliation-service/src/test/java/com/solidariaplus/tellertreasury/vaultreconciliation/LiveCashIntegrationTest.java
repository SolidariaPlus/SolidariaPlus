package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.solidariaplus.tellertreasury.vaultreconciliation.service.RevokedSessions;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveCashIntegrationTest extends KafkaIntegrationTest {

    private static final String TOPIC = "teller-transactions.events";

    /** MS-08: answers the net cash of a session, or fails while the value is null. */
    private static final HttpServer MS08 = fakeMs08();

    private static final List<String> MS08_TOKENS = new CopyOnWriteArrayList<>();
    private static volatile Long ms08Net;

    @LocalServerPort
    private int port;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper mapper;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private RevokedSessions revokedSessions;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void ms08(DynamicPropertyRegistry registry) {
        // Dynamic, to win over the property of the base class
        registry.add("spring.kafka.listener.auto-startup", () -> "true");
        registry.add(
                "solidaria.vault.teller-transactions.url",
                () -> "http://localhost:" + MS08.getAddress().getPort() + "/graphql");
    }

    @AfterAll
    static void stopMs08() {
        MS08.stop(0);
    }

    /** A token is "subject.ROLE". */
    @BeforeEach
    void stubs() {
        ms08Net = null;
        when(jwtDecoder.decode(any())).thenAnswer(call -> {
            String[] parts = call.<String>getArgument(0).split("[.]");
            if (parts.length != 2) {
                throw new BadJwtException("Unknown token");
            }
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

    @Test
    void sendsTheTellerTheNewExpectedCashWithinTwoSeconds() throws Exception {
        String session = open("live");
        try (Socket teller = connect("live.TELLER")) {
            publish(event(UUID.randomUUID(), session, "IN", 500));

            JsonNode notice = teller.next(Duration.ofSeconds(2));

            assertThat(notice.path("type").asString()).isEqualTo("expectedCash");
            assertThat(notice.path("sessionId").asString()).isEqualTo(session);
            assertThat(notice.path("expectedCash").asLong()).isEqualTo(1_500);
            assertThat(expected(session)).isEqualTo(1_500);
        }
    }

    @Test
    void countsARedeliveredEventOnceAndSubtractsTheCashPaidOut() {
        String session = open("again");
        String deposit = event(UUID.randomUUID(), session, "IN", 500);

        publish(deposit);
        publish(deposit);
        publish(event(UUID.randomUUID(), session, "OUT", 200));

        await().untilAsserted(() -> assertThat(expected(session)).isEqualTo(1_300));
    }

    @Test
    void sendsNothingAboutTheSessionOfAnotherTeller() throws Exception {
        String session = open("mine");
        try (Socket other = connect("other.TELLER")) {
            publish(event(UUID.randomUUID(), session, "IN", 500));
            await().untilAsserted(() -> assertThat(expected(session)).isEqualTo(1_500));

            assertThat(other.messages.poll(1, TimeUnit.SECONDS)).isNull();
        }
    }

    @Test
    void closesAWebSocketWithAnInvalidToken() throws Exception {
        try (Socket socket = new Socket()) {
            socket.send(Map.of("type", "authenticate", "token", "forged"));

            assertThat(socket.closed.poll(5, TimeUnit.SECONDS)).isEqualTo(1008);
        }
    }

    @Test
    void closesWithTheFigureOfMs08WhenItDivergesAndAlertsTheBoard() throws Exception {
        String session = open("diverged");
        ms08Net = 700L;
        try (Socket board = connect("chair.BOARD")) {
            JsonNode closed = close("diverged", session, "{valueCents: 100, quantity: 17}", null)
                    .path("data")
                    .path("closeSession");

            assertThat(closed.path("expectedCash").asLong()).isEqualTo(1_700);
            assertThat(closed.path("status").asString()).isEqualTo("RECONCILED");
            assertThat(MS08_TOKENS).contains("Bearer diverged.TELLER");
            assertThat(jdbc.sql("SELECT divergence AND teller_window_summary_cents = 1700 FROM till_sessions"
                                    + " WHERE session_id = :id")
                            .param("id", UUID.fromString(session))
                            .query(Boolean.class)
                            .single())
                    .isTrue();
            JsonNode alert = board.next(Duration.ofSeconds(5));
            assertThat(alert.path("type").asString()).isEqualTo("cashDivergence");
            assertThat(alert.path("ownFigure").asLong()).isEqualTo(1_000);
            assertThat(alert.path("tellerWindowFigure").asLong()).isEqualTo(1_700);
        }
    }

    @Test
    void closesWithItsOwnFigureWhenMs08DoesNotAnswerAndReportsTheDifference() throws Exception {
        String session = open("alone");
        try (Socket board = connect("chair.BOARD")) {
            JsonNode closed = close("alone", session, "{valueCents: 100, quantity: 9}", "a coin fell")
                    .path("data")
                    .path("closeSession");

            assertThat(closed.path("expectedCash").asLong()).isEqualTo(1_000);
            JsonNode notice = board.next(Duration.ofSeconds(5));
            assertThat(notice.path("type").asString()).isEqualTo("sessionDifference");
            assertThat(notice.path("difference").asLong()).isEqualTo(-100);
        }
    }

    /** Opens a session with 1000 cents. */
    private String open(String teller) {
        return graphql(
                        teller + ".TELLER",
                        "mutation { openSession(stationId: \"ST-01\", count: [{valueCents: 100, quantity: 10}])"
                                + " { sessionId } }")
                .path("data")
                .path("openSession")
                .path("sessionId")
                .asString();
    }

    private JsonNode close(String teller, String session, String count, String justification) {
        String reason = justification == null ? "" : ", justification: \"" + justification + "\"";
        return graphql(
                teller + ".TELLER",
                "mutation { closeSession(sessionId: \"" + session + "\", count: [" + count + "]" + reason
                        + ") { status expectedCash } }");
    }

    private JsonNode graphql(String token, String query) {
        try {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/graphql"))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(Map.of("query", query))))
                    .build();
            return mapper.readTree(
                    http.send(request, HttpResponse.BodyHandlers.ofString()).body());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private long expected(String session) {
        return jdbc.sql("SELECT expected_cash_cents FROM till_sessions WHERE session_id = :id")
                .param("id", UUID.fromString(session))
                .query(Long.class)
                .single();
    }

    private void publish(String event) {
        kafka.send(TOPIC, event).join();
    }

    private String event(UUID id, String session, String direction, long cents) {
        return mapper.writeValueAsString(Map.of(
                "specversion",
                "1.0",
                "id",
                id.toString(),
                "source",
                "/services/teller-transactions-service",
                "type",
                "ec.solidariaplus.cash.CashTransactionRecorded.v1",
                "data",
                Map.of("sessionId", session, "direction", direction, "totalCents", cents)));
    }

    private Socket connect(String token) throws Exception {
        Socket socket = new Socket();
        socket.send(Map.of("type", "authenticate", "token", token));
        assertThat(socket.next(Duration.ofSeconds(5)).path("type").asString()).isEqualTo("authenticated");
        return socket;
    }

    private final class Socket implements WebSocket.Listener, AutoCloseable {

        private final LinkedBlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final LinkedBlockingQueue<Integer> closed = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();
        private final WebSocket socket = http.newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/ws"), this)
                .join();

        void send(Map<String, String> message) {
            socket.sendText(mapper.writeValueAsString(message), true).join();
        }

        JsonNode next(Duration wait) throws InterruptedException {
            String message = messages.poll(wait.toMillis(), TimeUnit.MILLISECONDS);
            assertThat(message).as("message within " + wait).isNotNull();
            return mapper.readTree(message);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                messages.add(partial.toString());
                partial.setLength(0);
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closed.add(statusCode);
            return null;
        }

        @Override
        public void close() {
            socket.abort();
        }
    }

    private static HttpServer fakeMs08() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/graphql", exchange -> {
                MS08_TOKENS.add(exchange.getRequestHeaders().getFirst("Authorization"));
                Long net = ms08Net;
                byte[] body =
                        ("{\"data\":{\"sessionCashSummary\":{\"net\":" + net + "}}}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(net == null ? 500 : 200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

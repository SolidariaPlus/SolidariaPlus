package com.solidariaplus.savings.interestandcontributions.adapter.output;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

import com.solidaria.savings.contract.v1.AccountClosingBalance;
import com.solidaria.savings.contract.v1.CoreSavingsQueryServiceGrpc;
import com.solidaria.savings.contract.v1.ListClosingBalancesRequest;
import com.solidaria.savings.contract.v1.ListClosingBalancesResponse;
import com.solidaria.savings.contract.v1.Money;
import com.solidariaplus.savings.interestandcontributions.adapter.config.M2mTokenProvider;
import com.solidariaplus.savings.interestandcontributions.application.port.in.EvaluateArrearsUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetInterestReconciliationUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueExtraordinaryDueUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueOrdinaryDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunDailyAccrualUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunMonthlyCreditUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.SetInterestRateUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.contract.AsyncApiContract;
import com.solidariaplus.savings.interestandcontributions.domain.BusinessCalendar;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.MinutesReference;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunStatus;
import io.grpc.Grpc;
import io.grpc.InsecureServerCredentials;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The use cases over the real database and brokers, with a fake MS-03. */
@Tag("integration")
@SpringBootTest(
        properties = {
            "spring.grpc.server.port=0",
            "solidaria.contributions.page-size=2",
            "solidaria.contributions.core-savings.backoff=10ms",
            "spring.flyway.locations=classpath:db/migration,classpath:db/seed"
        })
class OutboundAdaptersIntegrationTest {

    private static final String EVENTS = "interest-and-contributions.events";
    private static final String QUEUE = "core-savings-service.interest-credit";
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");
    private static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4.1.4-management-alpine");
    private static final FakeCoreSavings CORE_SAVINGS = new FakeCoreSavings();
    private static final AsyncApiContract CONTRACT = AsyncApiContract.of("interest-and-contributions");

    static {
        POSTGRES.start();
        KAFKA.start();
        RABBIT.start();
    }

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("solidaria.contributions.amqp.host", RABBIT::getHost);
        registry.add("solidaria.contributions.amqp.port", RABBIT::getAmqpPort);
        registry.add("solidaria.contributions.amqp.virtual-host", () -> "/");
        registry.add("solidaria.contributions.amqp.username", RABBIT::getAdminUsername);
        registry.add("solidaria.contributions.amqp.password", RABBIT::getAdminPassword);
        registry.add("spring.grpc.client.channels.core-savings.address", () -> "localhost:" + CORE_SAVINGS.port());
    }

    @AfterAll
    static void stopFake() {
        CORE_SAVINGS.server.shutdownNow();
    }

    @MockitoBean(name = "solidariaJwtDecoder")
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private M2mTokenProvider token;

    @Autowired
    private RunDailyAccrualUseCase accrual;

    @Autowired
    private RunMonthlyCreditUseCase credit;

    @Autowired
    private SetInterestRateUseCase setRate;

    @Autowired
    private GetInterestReconciliationUseCase reconciliation;

    @Autowired
    private IssueOrdinaryDuesUseCase ordinaryDues;

    @Autowired
    private IssueExtraordinaryDueUseCase extraordinaryDue;

    @Autowired
    private EvaluateArrearsUseCase arrears;

    @Autowired
    private GetMemberDuesUseCase memberDues;

    @Autowired
    private RevokedSessionPort revokedSessions;

    @Autowired
    private TransactionPort transactions;

    @Autowired
    private OutboxPort outbox;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private KafkaTemplate<Object, Object> kafka;

    @Autowired
    private CachingConnectionFactory rabbitConnection;

    @Autowired
    private RabbitTemplate rabbit;

    @Autowired
    private JsonMapper mapper;

    @Test
    void everyColumnIsDocumentedAndTheSeedHasItsRows() {
        List<String> undocumented = jdbc.sql("""
                        SELECT c.relname || '.' || a.attname FROM pg_attribute a
                        JOIN pg_class c ON c.oid = a.attrelid
                        WHERE c.relnamespace = 'public'::regnamespace AND c.relkind = 'r'
                          AND c.relname <> 'flyway_schema_history' AND a.attnum > 0 AND NOT a.attisdropped
                          AND col_description(a.attrelid, a.attnum) IS NULL
                        """).query(String.class).list();
        int seeded = List.of(
                        "interest_rates WHERE effective_from < DATE '2026-01-01'",
                        "runs WHERE run_id::text LIKE '10000000-%'",
                        "daily_accruals WHERE account_id::text LIKE '20000000-%'",
                        "monthly_credits WHERE account_id::text LIKE '20000000-%'",
                        "dues WHERE member_id::text LIKE '30000000-%'",
                        "contribution_payments WHERE member_id::text LIKE '30000000-%'",
                        "due_settlements s JOIN dues d USING (due_id) WHERE d.member_id::text LIKE '30000000-%'",
                        "arrears_status WHERE member_id::text LIKE '30000000-%'",
                        "outbox WHERE event_key LIKE '30000000-%'",
                        "processed_events WHERE event_id LIKE 'synthetic-%'")
                .stream()
                .mapToInt(from -> jdbc.sql("SELECT COUNT(*) FROM " + from)
                        .query(Integer.class)
                        .single())
                .sum();

        assertThat(undocumented).isEmpty();
        assertThat(seeded).isEqualTo(119);
        assertThat(reconciliation.reconcile(YearMonth.of(2025, 12)).withinTolerance())
                .isTrue();
        assertThat(memberDues
                        .get(UUID.fromString("30000000-0000-4000-8000-000000000001"))
                        .totalOutstanding())
                .isEqualTo(MoneyCents.of(1_500));
    }

    @Test
    void accruesCreditsAndReachesKafkaAndRabbit() {
        when(token.getPassword()).thenReturn("m2m-token");
        declareCreditQueue();
        YearMonth lastMonth =
                YearMonth.from(BusinessCalendar.dateOf(Instant.now())).minusMonths(1);
        LocalDate day = lastMonth.atEndOfMonth();
        setRate.set(new SetInterestRateUseCase.Command("SAVINGS", new BigDecimal("0.0365"), day, "board"));
        CORE_SAVINGS.failuresLeft.set(1);

        assertThat(accrual.accrue(day).processed()).isEqualTo(3);
        assertThat(accrual.accrue(day).status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(credit.credit(lastMonth).processed()).isEqualTo(3);

        assertThat(CORE_SAVINGS.tokens).containsOnly("Bearer m2m-token");
        assertThat(reconciliation.reconcile(lastMonth).credited()).isEqualTo(MoneyCents.of(30));
        JsonNode summary = published(EVENTS, "DailyAccrualSummary", 1).getFirst();
        assertThat(summary.path("data").path("accruedCents").asLong()).isEqualTo(30);
        assertThat(summary.path("source").asString()).isEqualTo("/services/interest-and-contributions-service");
        published("audit.records", "AuditRecord", 1);
        for (int i = 0; i < 3; i++) {
            Message command = rabbit.receive(QUEUE, 10_000);
            assertThat(command).isNotNull();
            String body = new String(command.getBody(), StandardCharsets.UTF_8);
            assertThat(CONTRACT.validate("InterestCreditCommand", body)).isEmpty();
            assertThat(mapper.readTree(body).path("amountMinorUnits").asLong()).isEqualTo(10);
        }
    }

    @Test
    void collectsAndReversesDuesFromTheEventsOfTheOtherServices() {
        UUID member = UUID.randomUUID();
        UUID payment = UUID.randomUUID();
        event("member-management.events", "ec.solidariaplus.membership.MemberAdmitted.v1", Map.of("memberId", member));
        await().atMost(Duration.ofSeconds(60))
                .ignoreExceptions()
                .untilAsserted(() -> assertThat(memberDues.get(member).dues()).isEmpty());

        YearMonth period =
                YearMonth.from(BusinessCalendar.dateOf(Instant.now())).minusMonths(2);
        ordinaryDues.issue(period);
        extraordinaryDue.issue(new IssueExtraordinaryDueUseCase.Command(
                MoneyCents.of(100),
                period.atDay(20),
                new MinutesReference("ASM-" + System.nanoTime(), period.atDay(1)),
                "board"));
        assertThat(arrears.evaluate(BusinessCalendar.dateOf(Instant.now()))).isEqualTo(1);
        published(EVENTS, "MemberInArrears", 1);

        event(
                "teller-transactions.events",
                "ec.solidariaplus.cash.ContributionPaymentReceived.v1",
                Map.of(
                        "paymentId",
                        payment,
                        "transactionId",
                        UUID.randomUUID(),
                        "memberId",
                        member,
                        "amountCents",
                        600,
                        "occurredAt",
                        Instant.now().toString()));
        published(EVENTS, "ArrearsCleared", 1);
        assertThat(memberDues.get(member).dues()).isEmpty();

        event(
                "teller-transactions.events",
                "ec.solidariaplus.cash.ContributionPaymentReversed.v1",
                Map.of(
                        "reversalId",
                        UUID.randomUUID(),
                        "paymentId",
                        payment,
                        "transactionId",
                        UUID.randomUUID(),
                        "occurredAt",
                        Instant.now().toString()));
        published(EVENTS, "PaymentReversalCompleted", 1);
        assertThat(memberDues.get(member).totalOutstanding()).isEqualTo(MoneyCents.of(600));
    }

    @Test
    void revocationsCoverOneSessionOrEveryTokenIssuedBefore() {
        Instant now = Instant.now();
        revokedSessions.save("sid-1", now.plusSeconds(600));
        revokedSessions.saveSubject("sub-1", now, now.plusSeconds(600));

        assertThat(revokedSessions.isRevoked("sid-1", "other", now)).isTrue();
        assertThat(revokedSessions.isRevoked("sid-2", "sub-1", now.minusSeconds(5)))
                .isTrue();
        assertThat(revokedSessions.isRevoked("sid-2", "sub-1", now.plusSeconds(5)))
                .isFalse();
        assertThat(revokedSessions.isRevoked(null, null, null)).isFalse();
    }

    @Test
    void anEventIsStoredOnlyWithItsChange() {
        DomainEvent event = new DomainEvent.ArrearsCleared(UUID.randomUUID(), Instant.now());

        assertThatThrownBy(() -> outbox.publish(List.of(event))).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> transactions.run(() -> {
                    outbox.publish(List.of(event));
                    throw new IllegalStateException("rolled back");
                }))
                .hasMessage("rolled back");

        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox WHERE event_key = :key")
                        .param("key", event.key())
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    private void declareCreditQueue() {
        RabbitAdmin admin = new RabbitAdmin(rabbitConnection);
        DirectExchange jobs = new DirectExchange("solidaria.jobs");
        Queue queue = new Queue(QUEUE);
        Binding binding = BindingBuilder.bind(queue).to(jobs).with(QUEUE);
        admin.declareExchange(jobs);
        admin.declareQueue(queue);
        admin.declareBinding(binding);
    }

    private void event(String topic, String type, Map<String, Object> data) {
        kafka.send(
                topic,
                "key",
                mapper.writeValueAsString(Map.of(
                        "specversion",
                        "1.0",
                        "id",
                        UUID.randomUUID().toString(),
                        "source",
                        "/test",
                        "type",
                        type,
                        "time",
                        Instant.now().toString(),
                        "data",
                        data)));
    }

    /** Waits for the events of a type and checks each one against the AsyncAPI contract. */
    private List<JsonNode> published(String topic, String name, int atLeast) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "check-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest");
        List<JsonNode> found = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            long deadline = System.currentTimeMillis() + 60_000;
            while (found.size() < atLeast && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    JsonNode event = mapper.readTree(record.value());
                    if (event.path("type").asString().contains("." + name + ".")) {
                        assertThat(CONTRACT.validate(name + "Event", record.value()))
                                .isEmpty();
                        found.add(event);
                    }
                });
            }
        }
        assertThat(found).hasSizeGreaterThanOrEqualTo(atLeast);
        return found;
    }

    /** Three accounts of 1,000.00, served as MS-03 pages them. */
    private static final class FakeCoreSavings extends CoreSavingsQueryServiceGrpc.CoreSavingsQueryServiceImplBase
            implements ServerInterceptor {

        private final List<UUID> accounts = List.of(new UUID(1, 1), new UUID(1, 2), new UUID(1, 3));
        private final List<String> tokens = new CopyOnWriteArrayList<>();
        private final AtomicInteger failuresLeft = new AtomicInteger();
        private final Server server;

        FakeCoreSavings() {
            try {
                server = Grpc.newServerBuilderForPort(0, InsecureServerCredentials.create())
                        .addService(ServerInterceptors.intercept(this, this))
                        .build()
                        .start();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        int port() {
            return server.getPort();
        }

        @Override
        public <Q, S> ServerCall.Listener<Q> interceptCall(
                ServerCall<Q, S> call, Metadata headers, ServerCallHandler<Q, S> next) {
            tokens.add(headers.get(Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER)));
            return next.startCall(call, headers);
        }

        @Override
        public void listClosingBalances(
                ListClosingBalancesRequest request, StreamObserver<ListClosingBalancesResponse> observer) {
            if (failuresLeft.getAndDecrement() > 0) {
                observer.onError(Status.UNAVAILABLE.asRuntimeException());
                return;
            }
            int from = request.getPageToken().isEmpty()
                    ? 0
                    : accounts.indexOf(UUID.fromString(request.getPageToken())) + 1;
            int to = Math.min(from + request.getPageSize(), accounts.size());
            ListClosingBalancesResponse.Builder response = ListClosingBalancesResponse.newBuilder();
            accounts.subList(from, to)
                    .forEach(account -> response.addBalances(AccountClosingBalance.newBuilder()
                            .setAccountId(account.toString())
                            .setMemberId(UUID.randomUUID().toString())
                            .setBalance(
                                    Money.newBuilder().setCurrencyCode("USD").setMinorUnits(100_000))));
            if (to < accounts.size()) {
                response.setNextPageToken(accounts.get(to - 1).toString());
            }
            observer.onNext(response.build());
            observer.onCompleted();
        }
    }
}

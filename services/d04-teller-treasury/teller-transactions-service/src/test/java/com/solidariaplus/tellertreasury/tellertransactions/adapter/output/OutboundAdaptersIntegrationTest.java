package com.solidariaplus.tellertreasury.tellertransactions.adapter.output;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.M2mTokenProvider;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ApplyReversalReplyUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.AuthorizeReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOpenSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOutstandingDuesUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetSessionCashSummaryUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.IssueWithdrawalCodeUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListMyReceiptsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListTransactionsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordCollectionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordWithdrawalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ReplicateSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RequestReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResolveUncertainUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.VerifyReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.FolioPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.LoanPayablePort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.ViewerRole;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalAuthorization;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalCode;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.grpc.Metadata;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The use cases over the real database, cache and broker, with fake MS-03, MS-04 and MS-07. */
@Tag("integration")
@SpringBootTest(
        properties = {
            "spring.flyway.locations=classpath:db/migration,classpath:db/seed",
            "solidaria.teller.core-savings.deadline=5s",
            "solidaria.teller.resolver.interval-ms=3600000",
            "solidaria.teller.hmac.receipt-key=test-receipt-key",
            "solidaria.teller.hmac.withdrawal-code-key=test-code-key"
        })
class OutboundAdaptersIntegrationTest {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");
    private static final GenericContainer<?> VALKEY =
            new GenericContainer<>("valkey/valkey:8.1.3-alpine").withExposedPorts(6379);
    private static final FakeServices SERVICES = new FakeServices();
    private static final List<ConsumerRecord<String, String>> PUBLISHED = new ArrayList<>();

    static {
        POSTGRES.start();
        KAFKA.start();
        VALKEY.start();
    }

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.data.redis.host", VALKEY::getHost);
        registry.add("spring.data.redis.port", () -> VALKEY.getMappedPort(6379));
        for (String channel : List.of("core-savings", "contributions", "portfolio")) {
            registry.add("spring.grpc.client.channels." + channel + ".address", SERVICES::address);
        }
    }

    @AfterAll
    static void stopFakes() {
        SERVICES.stop();
    }

    @MockitoBean(name = "solidariaJwtDecoder")
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private M2mTokenProvider serviceToken;

    @Autowired
    private ReplicateSessionUseCase sessions;

    @Autowired
    private RecordCollectionUseCase collections;

    @Autowired
    private RecordWithdrawalUseCase withdrawals;

    @Autowired
    private IssueWithdrawalCodeUseCase codes;

    @Autowired
    private ResolveUncertainUseCase resolver;

    @Autowired
    private RequestReversalUseCase reversalRequests;

    @Autowired
    private AuthorizeReversalUseCase authorizations;

    @Autowired
    private ApplyReversalReplyUseCase replies;

    @Autowired
    private ListTransactionsUseCase listing;

    @Autowired
    private GetReceiptUseCase receipts;

    @Autowired
    private VerifyReceiptUseCase verification;

    @Autowired
    private GetSessionCashSummaryUseCase summaries;

    @Autowired
    private GetOutstandingDuesUseCase dues;

    @Autowired
    private GetOpenSessionUseCase openSessions;

    @Autowired
    private ListMyReceiptsUseCase myReceipts;

    @Autowired
    private LoanPayablePort loans;

    @Autowired
    private RevokedSessionPort revocations;

    @Autowired
    private TransactionPort transactions;

    @Autowired
    private FolioPort folios;

    @Autowired
    private UnitOfWorkPort unitOfWork;

    @Autowired
    private SavingsAccountPort savings;

    @Autowired
    private CircuitBreakerRegistry breakers;

    private final Subject teller = new Subject("teller-" + UUID.randomUUID());
    private final SessionId session = new SessionId(UUID.randomUUID());

    @BeforeEach
    void openSession() {
        SERVICES.savings = FakeServices.Savings.RECORD;
        SERVICES.displayDown = false;
        breakers.circuitBreaker("core-savings").reset();
        when(serviceToken.token()).thenReturn("service-token");
        sessions.opened(
                UUID.randomUUID(),
                TillSession.open(
                        session, teller, "ST-09", new MoneyCents(200_000), LocalDate.of(2026, 12, 27), Instant.now()));
    }

    @Test
    void recordsACollectionWithItsFolioReceiptAndEvents() {
        MemberId member = member();
        Jwt user = Jwt.withTokenValue("user-token")
                .header("alg", "none")
                .subject(teller.value())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(user));
        Transaction recorded;
        try {
            recorded = collections.record(collection(
                    member,
                    item(Purpose.SAVINGS_DEPOSIT, 5_000, null),
                    item(Purpose.ORDINARY_CONTRIBUTION, 500, null),
                    item(Purpose.LOAN_INSTALMENT, 1_000, UUID.randomUUID())));
        } finally {
            SecurityContextHolder.clearContext();
        }

        Metadata sent = SERVICES.headers.getLast();
        assertThat(sent.get(key("Authorization"))).isEqualTo("Bearer service-token");
        assertThat(sent.get(key("X-User-Token"))).isEqualTo("user-token");

        Transaction stored = transactions.findById(recorded.id()).orElseThrow();
        assertThat(stored.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(stored.items().items())
                .containsExactlyInAnyOrderElementsOf(recorded.items().items());
        assertThat(stored.movementId()).isPresent();
        var folio = stored.folio().orElseThrow();
        Viewer owner = new Viewer(ViewerRole.MEMBER, member);
        assertThat(receipts.receipt(folio, owner).id()).isEqualTo(stored.id());
        String code = stored.verificationCode().orElseThrow().value();
        assertThat(verification.verify(folio, new MoneyCents(6_500), code, owner))
                .isTrue();
        // RF-08-14: an altered receipt does not verify
        assertThat(verification.verify(folio, new MoneyCents(6_501), code, owner))
                .isFalse();
        assertThat(summaries.summary(session)).isEqualTo(new SessionCashSummary(6_500, 0, 0, 6_500, 1, 0));

        awaitEvent("CashTransactionRecorded", member.value().toString());
        awaitEvent("ContributionPaymentReceived", member.value().toString());
        awaitEvent("LoanPaymentReceived", member.value().toString());
    }

    @Test
    void theReceiptsOfAMemberComeNewestFirstByCursor() {
        MemberId member = member();
        Transaction older = collections.record(collection(member, item(Purpose.ORDINARY_CONTRIBUTION, 100, null)));
        Transaction newer = collections.record(collection(member, item(Purpose.ORDINARY_CONTRIBUTION, 200, null)));

        var first = myReceipts.receipts(member, 1, null);
        var second = myReceipts.receipts(member, 1, first.endCursor());

        assertThat(first.rows()).extracting(Transaction::id).containsExactly(newer.id());
        assertThat(second.rows()).extracting(Transaction::id).containsExactly(older.id());
        assertThat(second.hasNextPage()).isFalse();
    }

    @Test
    void onlyAnOpenSessionIsTheTillOfTheTeller() {
        assertThat(openSessions.open(teller).orElseThrow().session().id()).isEqualTo(session);

        sessions.closed(UUID.randomUUID(), session, Instant.now());

        assertThat(openSessions.open(teller)).isEmpty();
    }

    @Test
    void rejectedAndRolledBackOperationsLeaveNoFolioGap() {
        long first = folios();
        SERVICES.savings = FakeServices.Savings.REJECT;
        assertThatThrownBy(() -> collections.record(collection(member(), deposit(700))))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("rejected");
        assertThatThrownBy(() -> unitOfWork.run(() -> {
                    folios.next(2026);
                    throw new IllegalStateException("boom");
                }))
                .hasMessage("boom");

        assertThat(folios()).isEqualTo(first + 1);
    }

    /** Folio gate of RF-08-01: no gap and no duplicate under simultaneous transactions. */
    @Test
    void fiftySimultaneousTransactionsGetFiftyConsecutiveFolios() throws Exception {
        long first = folios();
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(50)) {
            var tasks = IntStream.range(0, 50)
                    .mapToObj(i -> executor.submit(() -> {
                        start.await();
                        return collections.record(collection(member(), deposit(100)));
                    }))
                    .toList();
            start.countDown();
            List<Long> assigned = new ArrayList<>();
            for (var task : tasks) {
                assigned.add(task.get().folio().orElseThrow().sequence());
            }
            assertThat(assigned)
                    .containsExactlyInAnyOrderElementsOf(LongStream.rangeClosed(first + 1, first + 50)
                            .boxed()
                            .toList());
        }
    }

    @Test
    void anUnansweredMovementIsResolvedWithoutSendingItAgain() {
        SERVICES.savings = FakeServices.Savings.ANSWER_LATE;
        Transaction pending = collections.record(collection(member(), deposit(900)));
        assertThat(pending.status()).isEqualTo(TransactionStatus.UNRESOLVED);
        assertThat(transactions.findUnresolvedOf(teller, 10))
                .extracting(Transaction::id)
                .containsExactly(pending.id());

        resolver.resolve();

        assertThat(transactions.findById(pending.id()).orElseThrow().status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(transactions.countResolverAttempts(pending.id())).isEqualTo(1);
        assertThat(SERVICES.commands)
                .filteredOn(command -> command.endsWith(pending.idempotencyKey().toString()))
                .hasSize(1);
    }

    @Test
    void refusedCredentialsDoNotOpenTheCircuit() {
        SERVICES.savings = FakeServices.Savings.NO_USER;

        for (int i = 0; i < 12; i++) {
            var outcome = savings.record(
                    new SavingsAccountPort.Movement(UUID.randomUUID(), member(), Direction.IN, new MoneyCents(100)));
            assertThat(outcome).isInstanceOf(SavingsAccountPort.Outcome.NoAnswer.class);
        }

        assertThat(breakers.circuitBreaker("core-savings").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void anOpenCircuitAnswersNothingWithoutCallingMs03() {
        breakers.circuitBreaker("core-savings").transitionToOpenState();
        int sent = SERVICES.commands.size();

        var outcome = savings.record(
                new SavingsAccountPort.Movement(UUID.randomUUID(), member(), Direction.IN, new MoneyCents(100)));

        assertThat(outcome).isInstanceOf(SavingsAccountPort.Outcome.NoAnswer.class);
        assertThat(SERVICES.commands).hasSize(sent);
    }

    @Test
    void aWithdrawalCodeLocksAfterThreeFailuresAndIsUsedOnce() {
        MemberId member = member();
        String code = codes.issue(member).code().value();
        WithdrawalCode wrong = new WithdrawalCode(code.equals("000000") ? "111111" : "000000");
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> withdraw(member, wrong)).isInstanceOf(DomainException.class);
        }
        assertThatThrownBy(() -> withdraw(member, new WithdrawalCode(code))).isInstanceOf(DomainException.class);
        awaitEvent("AuditRecord", member.value().toString());

        MemberId other = member();
        WithdrawalCode valid = codes.issue(other).code();
        assertThat(withdraw(other, valid).status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThatThrownBy(() -> withdraw(other, valid)).isInstanceOf(DomainException.class);
    }

    @Test
    void aReversalNeedsTheBoardAndWaitsForTheContributionReply() {
        MemberId member = member();
        TransactionItem contribution = item(Purpose.EXTRAORDINARY_CONTRIBUTION, 300, null);
        Transaction original = collections.record(collection(member, deposit(400), contribution));

        Reversal requested = reversalRequests.request(original.id(), "Wrong member", teller);
        authorizations.authorize(requested.id(), new Subject("board-1"));
        replies.apply(new ApplyReversalReplyUseCase.Reply(
                UUID.randomUUID(),
                "PaymentReversalCompleted",
                requested.id(),
                CompensationStep.CONTRIBUTION_PAYMENT,
                contribution.itemId(),
                true,
                null));

        var page = listing.list(
                new TransactionPort.Filter(session, null, ReversalStatus.COMPLETED),
                10,
                null,
                new Viewer(ViewerRole.TELLER, null));
        assertThat(page.rows()).singleElement().satisfies(row -> {
            assertThat(row.transaction().status()).isEqualTo(TransactionStatus.REVERSED);
            assertThat(row.reversal().steps()).containsKeys(CompensationStep.SAVINGS_MOVEMENT);
        });
        var all = new TransactionPort.Filter(session, LocalDate.of(2026, 12, 27), null);
        var teller = new Viewer(ViewerRole.TELLER, null);
        var head = listing.list(all, 1, null, teller);
        assertThat(head.hasNextPage()).isTrue();
        assertThat(listing.list(all, 1, head.endCursor(), teller).rows()).hasSize(1);
        assertThat(SERVICES.commands).anyMatch(command -> command.startsWith("DEBIT "));

        String transaction = original.id().value().toString();
        awaitEvent("AuthorizationRequested", requested.id().value().toString());
        awaitEvent("ContributionPaymentReversed", member.value().toString());
        awaitEvent("ReversalCompleted", transaction);
    }

    @Test
    void aRejectedCompensationLeavesTheReversalFailedAtThatStep() {
        MemberId member = member();
        TransactionItem contribution = item(Purpose.ORDINARY_CONTRIBUTION, 500, null);
        Transaction original = collections.record(collection(member, deposit(400), contribution));
        Reversal requested = reversalRequests.request(original.id(), "Wrong amount", teller);
        authorizations.authorize(requested.id(), new Subject("board-1"));

        replies.apply(new ApplyReversalReplyUseCase.Reply(
                UUID.randomUUID(),
                "PaymentReversalCompleted",
                requested.id(),
                CompensationStep.CONTRIBUTION_PAYMENT,
                contribution.itemId(),
                false,
                "PAYMENT_NOT_FOUND"));

        var failed = listing.list(
                new TransactionPort.Filter(session, null, ReversalStatus.FAILED),
                10,
                null,
                new Viewer(ViewerRole.TELLER, null));
        assertThat(failed.rows())
                .singleElement()
                .satisfies(row -> assertThat(row.transaction().status()).isEqualTo(TransactionStatus.COMPLETED));
        awaitEvent("ReversalFailed", original.id().value().toString());
    }

    @Test
    void displayClientsDegradeWhenTheirServiceIsDown() {
        MemberId member = member();
        assertThat(dues.dues(member).totalOutstanding()).isEqualTo(new MoneyCents(500));
        assertThat(loans.amountPayable(member))
                .hasValueSatisfying(list -> assertThat(list).hasSize(1));

        SERVICES.displayDown = true;

        assertThat(loans.amountPayable(member)).isEmpty();
        assertThatThrownBy(() -> dues.dues(member)).isInstanceOf(DomainException.class);
    }

    @Test
    void revocationsRejectASessionOrEveryEarlierTokenOfASubject() {
        Instant now = Instant.now();
        Instant expiry = now.plus(Duration.ofMinutes(5));
        revocations.revokeSession("sid-1", expiry);
        revocations.revokeSubject("subject-1", now, expiry);

        assertThat(revocations.isRevoked("sid-1", "someone", now)).isTrue();
        assertThat(revocations.isRevoked("sid-2", "subject-1", now.minusSeconds(1)))
                .isTrue();
        assertThat(revocations.isRevoked("sid-2", "subject-1", now.plusSeconds(1)))
                .isFalse();
    }

    private static Metadata.Key<String> key(String name) {
        return Metadata.Key.of(name, Metadata.ASCII_STRING_MARSHALLER);
    }

    private static MemberId member() {
        return new MemberId(UUID.randomUUID());
    }

    private static TransactionItem item(Purpose purpose, long cents, UUID loan) {
        return new TransactionItem(UUID.randomUUID(), purpose, new MoneyCents(cents), loan);
    }

    private static TransactionItem deposit(long cents) {
        return item(Purpose.SAVINGS_DEPOSIT, cents, null);
    }

    private RecordCollectionUseCase.Command collection(MemberId member, TransactionItem... items) {
        MoneyCents total =
                List.of(items).stream().map(TransactionItem::amount).reduce(MoneyCents.ZERO, MoneyCents::plus);
        return new RecordCollectionUseCase.Command(UUID.randomUUID(), teller, member, total, List.of(items));
    }

    private Transaction withdraw(MemberId member, WithdrawalCode code) {
        return withdrawals.record(new RecordWithdrawalUseCase.Command(
                UUID.randomUUID(), teller, member, new MoneyCents(100), new WithdrawalAuthorization.Code(code)));
    }

    private long folios() {
        return unitOfWork.execute(() -> folios.next(2026)).sequence();
    }

    /** Waits for the relayed event and checks it against the AsyncAPI contract. */
    private static void awaitEvent(String name, String key) {
        AtomicReference<String> found = new AtomicReference<>();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(
                Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        KAFKA.getBootstrapServers(),
                        ConsumerConfig.GROUP_ID_CONFIG,
                        "test-" + UUID.randomUUID(),
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                        "earliest"),
                new StringDeserializer(),
                new StringDeserializer())) {
            consumer.subscribe(List.of("teller-transactions.events", "audit.records"));
            Awaitility.await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(200)).forEach(PUBLISHED::add);
                PUBLISHED.stream()
                        .filter(record -> record.key().equals(key))
                        .filter(record -> type(record.value()).endsWith("." + name + ".v1"))
                        .findFirst()
                        .ifPresent(record -> {
                            assertThat(new String(
                                            record.headers()
                                                    .lastHeader("traceparent")
                                                    .value(),
                                            StandardCharsets.UTF_8))
                                    .startsWith("00-");
                            found.set(record.value());
                        });
                return found.get() != null;
            });
        }
        assertThat(AsyncApiContract.validate(name + "Event", found.get())).isEmpty();
    }

    private static String type(String event) {
        JsonNode node = JsonMapper.shared().readTree(event);
        return node.path("type").asString("");
    }
}

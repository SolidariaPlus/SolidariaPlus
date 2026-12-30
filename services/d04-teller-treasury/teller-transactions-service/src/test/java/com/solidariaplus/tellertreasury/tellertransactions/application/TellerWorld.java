package com.solidariaplus.tellertreasury.tellertransactions.application;

import com.solidariaplus.tellertreasury.tellertransactions.application.command.AuthorizeReversalService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.CashOperationRecorder;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.CollectionService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.ReceiptIssuer;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.RequestReversalService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.ReversalReplyService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.ReversalSaga;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.RevokeSessionService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.SessionReplicaService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.TransactionSettlement;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.UncertainTransactionResolver;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.WithdrawalCodeService;
import com.solidariaplus.tellertreasury.tellertransactions.application.command.WithdrawalService;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordCollectionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResendOperationUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.AuditPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.FolioPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.HmacPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.OutboxPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ProcessedEventPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ReversalPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SessionReplicaPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.TransactionPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.UnitOfWorkPort;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.WithdrawalCodePort;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.ListTransactionsService;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.OutstandingDuesService;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.ReceiptQueryService;
import com.solidariaplus.tellertreasury.tellertransactions.application.query.SessionCashSummaryService;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.event.DomainEvent;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.CompensationStep;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashFlow;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.CashLimitPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionKind;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeAttempt;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.CodeChallenge;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.LockoutPolicy;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

/** The application wired to in-memory ports. */
public final class TellerWorld {

    public static final Subject TELLER = new Subject("teller-1");
    public static final Subject BOARD = new Subject("board-1");
    public static final MemberId MEMBER = new MemberId(UUID.randomUUID());

    public Instant now = Instant.parse("2026-10-01T14:00:00Z");
    public final Map<TransactionId, Transaction> transactions = new LinkedHashMap<>();
    public final Map<ReversalId, Reversal> reversals = new LinkedHashMap<>();
    public final Map<SessionId, TillSession> sessions = new HashMap<>();
    public final List<DomainEvent> events = new ArrayList<>();
    public final List<AuditPort.Entry> audit = new ArrayList<>();
    public final List<SavingsAccountPort.Movement> movements = new ArrayList<>();
    public final List<TransactionPort.ResolverOutcome> attempts = new ArrayList<>();
    public final Set<UUID> processed = new HashSet<>();
    public final Set<String> revoked = new HashSet<>();
    public boolean failSigning;
    public boolean failDues;
    public TransactionId unsignable;
    private long nextFolio = 1;

    /** MS-03: what the next calls answer, and what it has really recorded. */
    public SavingsAccountPort.Outcome answer;

    public final Map<UUID, UUID> recorded = new HashMap<>();

    private final Map<MemberId, CodeChallenge> codes = new HashMap<>();
    private final Map<MemberId, Instant> locks = new HashMap<>();
    private final Map<TransactionId, Integer> attemptCounts = new HashMap<>();

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private final TellerSettings settings = new TellerSettings(
            new CashLimitPolicy(new MoneyCents(50000)),
            new ReversalPolicy(Duration.ofHours(24)),
            new LockoutPolicy(3, Duration.ofMinutes(15)),
            Duration.ofSeconds(30),
            3,
            100);

    private final UnitOfWorkPort unitOfWork = new UnitOfWorkPort() {
        @Override
        public <T> T execute(Supplier<T> work) {
            long folio = nextFolio;
            int published = events.size();
            boolean done = false;
            try {
                T result = work.get();
                done = true;
                return result;
            } finally {
                if (!done) {
                    nextFolio = folio;
                    events.subList(published, events.size()).clear();
                }
            }
        }
    };

    private final TransactionPort transactionPort = new TransactionPort() {
        @Override
        public void save(Transaction transaction) {
            transactions.put(transaction.id(), transaction);
        }

        @Override
        public Optional<Transaction> findById(TransactionId id) {
            return Optional.ofNullable(transactions.get(id));
        }

        @Override
        public Optional<Transaction> lockById(TransactionId id) {
            return findById(id);
        }

        @Override
        public Optional<Transaction> findReversalOf(TransactionId originalId) {
            return transactions.values().stream()
                    .filter(t -> t.reverses().filter(originalId::equals).isPresent())
                    .findFirst();
        }

        @Override
        public Optional<Transaction> findByIdempotencyKey(UUID key) {
            return transactions.values().stream()
                    .filter(t -> t.idempotencyKey().equals(key))
                    .findFirst();
        }

        @Override
        public Optional<Transaction> findByFolio(Folio folio) {
            return transactions.values().stream()
                    .filter(t -> t.folio().filter(folio::equals).isPresent())
                    .findFirst();
        }

        @Override
        public List<Transaction> findUnresolvedOf(Subject teller, int limit) {
            return transactions.values().stream()
                    .filter(t -> t.kind() == TransactionKind.OPERATION)
                    .filter(t -> t.status() == TransactionStatus.UNRESOLVED)
                    .filter(t -> t.origin().teller().equals(teller))
                    .limit(limit)
                    .toList();
        }

        @Override
        public List<CashFlow> cashFlows(SessionId sessionId) {
            return transactions.values().stream()
                    .filter(t -> t.origin().sessionId().equals(sessionId))
                    .map(CashFlow::of)
                    .toList();
        }

        @Override
        public List<Transaction> list(Filter filter, int limit, String after) {
            List<Transaction> all = List.copyOf(transactions.values());
            int from = 0;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id().value().toString().equals(after)) {
                    from = i + 1;
                }
            }
            return all.stream().skip(from).limit(limit).toList();
        }

        @Override
        public List<Transaction> receiptsOf(MemberId member, int limit, String after) {
            List<Transaction> own = new ArrayList<>(transactions.values().stream()
                    .filter(t -> t.folio().isPresent() && t.origin().memberId().equals(member))
                    .toList());
            Collections.reverse(own);
            int from = 0;
            for (int i = 0; i < own.size(); i++) {
                if (own.get(i).id().value().toString().equals(after)) {
                    from = i + 1;
                }
            }
            return own.stream().skip(from).limit(limit).toList();
        }

        @Override
        public List<Transaction> findUncertain(Instant pendingBefore, int limit) {
            return transactions.values().stream()
                    .filter(t -> t.kind() == TransactionKind.OPERATION && !t.isSettled())
                    .filter(t -> t.status() == TransactionStatus.UNRESOLVED
                            || t.origin().createdAt().isBefore(pendingBefore))
                    .limit(limit)
                    .toList();
        }

        @Override
        public void recordResolverAttempt(TransactionId id, ResolverOutcome outcome) {
            attempts.add(outcome);
            attemptCounts.merge(id, 1, Integer::sum);
        }

        @Override
        public int countResolverAttempts(TransactionId id) {
            return attemptCounts.getOrDefault(id, 0);
        }
    };

    private final ReversalPort reversalPort = new ReversalPort() {
        @Override
        public void save(Reversal reversal) {
            reversals.put(reversal.id(), reversal);
        }

        @Override
        public Optional<Reversal> findById(ReversalId id) {
            return Optional.ofNullable(reversals.get(id));
        }

        @Override
        public Optional<Reversal> lockById(ReversalId id) {
            return findById(id);
        }

        @Override
        public List<Reversal> findAwaitingSavings(int limit) {
            return reversals.values().stream()
                    .filter(r ->
                            r.status() == ReversalStatus.IN_PROGRESS && r.awaits(CompensationStep.SAVINGS_MOVEMENT))
                    .limit(limit)
                    .toList();
        }

        @Override
        public Optional<Reversal> findByTransaction(TransactionId id) {
            return reversals.values().stream()
                    .filter(r -> r.transactionId().equals(id))
                    .findFirst();
        }
    };

    private final SessionReplicaPort sessionPort = new SessionReplicaPort() {
        @Override
        public void save(TillSession session) {
            sessions.put(session.id(), session);
        }

        @Override
        public Optional<TillSession> findById(SessionId id) {
            return Optional.ofNullable(sessions.get(id));
        }

        @Override
        public Optional<TillSession> findOpenByTeller(Subject teller) {
            return lockOpenByTeller(teller);
        }

        @Override
        public Optional<TillSession> lockOpenByTeller(Subject teller) {
            return sessions.values().stream()
                    .filter(s -> s.isOpen() && s.teller().equals(teller))
                    .findFirst();
        }
    };

    private final FolioPort folios = year -> new Folio(year, nextFolio++);

    private final HmacPort hmac = (key, content) -> {
        if (failSigning
                || unsignable != null
                        && new String(content, StandardCharsets.UTF_8)
                                .contains(unsignable.value().toString())) {
            throw new IllegalStateException("signer down");
        }
        return (key + new String(content, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
    };

    private final SavingsAccountPort savings = new SavingsAccountPort() {
        @Override
        public Outcome record(Movement movement) {
            movements.add(movement);
            if (answer != null) {
                return answer;
            }
            return new Outcome.Recorded(recorded.computeIfAbsent(movement.idempotencyKey(), key -> UUID.randomUUID()));
        }

        @Override
        public Outcome findByIdempotencyKey(UUID key) {
            if (answer instanceof Outcome.NoAnswer) {
                return answer;
            }
            UUID movement = recorded.get(key);
            return movement == null ? new Outcome.NotFound() : new Outcome.Recorded(movement);
        }
    };

    private final WithdrawalCodePort codePort = new WithdrawalCodePort() {
        @Override
        public void save(MemberId member, CodeChallenge challenge) {
            codes.put(member, challenge);
        }

        @Override
        public Optional<CodeAttempt> attempt(MemberId member, Function<CodeChallenge, CodeAttempt> attempt) {
            return Optional.ofNullable(codes.get(member)).map(challenge -> {
                CodeAttempt result = attempt.apply(challenge);
                result.remaining().ifPresentOrElse(c -> codes.put(member, c), () -> codes.remove(member));
                return result;
            });
        }

        @Override
        public void lock(MemberId member, Instant until) {
            locks.put(member, until);
        }

        @Override
        public Optional<Instant> lockedUntil(MemberId member) {
            return Optional.ofNullable(locks.get(member));
        }
    };

    private final OutboxPort outbox = events::addAll;
    private final AuditPort auditPort = audit::add;
    private final ProcessedEventPort processedEvents = (id, type) -> processed.add(id);

    private final RevokedSessionPort revokedSessions = new RevokedSessionPort() {
        @Override
        public void revokeSession(String sessionId, Instant expiresAt) {
            revoked.add(sessionId);
        }

        @Override
        public void revokeSubject(String subject, Instant revokedAt, Instant expiresAt) {
            revoked.add("subject:" + subject);
        }

        @Override
        public boolean isRevoked(String sessionId, String subject, Instant issuedAt) {
            return revoked.contains(sessionId);
        }
    };

    private final RandomGenerator random = () -> 123456L;

    private final ContributionDuesPort duesPort = member -> {
        if (failDues) {
            throw new IllegalStateException("MS-04 down");
        }
        return new ContributionDuesPort.OutstandingDues(member, List.of(), MoneyCents.ZERO);
    };

    private final ReceiptIssuer issuer = new ReceiptIssuer(folios, hmac, clock);
    private final TransactionSettlement settlement =
            new TransactionSettlement(unitOfWork, transactionPort, issuer, outbox);
    private final CashOperationRecorder recorder =
            new CashOperationRecorder(unitOfWork, transactionPort, sessionPort, savings, settlement, clock);
    private final ReversalSaga saga =
            new ReversalSaga(unitOfWork, transactionPort, reversalPort, savings, issuer, outbox, settings, clock);

    public final ResendOperationUseCase resend = recorder;
    public final CollectionService collections = new CollectionService(recorder);
    public final WithdrawalCodeService withdrawalCodes =
            new WithdrawalCodeService(unitOfWork, codePort, hmac, auditPort, settings, random, clock);
    public final WithdrawalService withdrawals = new WithdrawalService(recorder, withdrawalCodes, settings);
    public final UncertainTransactionResolver resolver =
            new UncertainTransactionResolver(unitOfWork, transactionPort, savings, settlement, saga, settings, clock);
    public final RequestReversalService requestReversal =
            new RequestReversalService(unitOfWork, transactionPort, reversalPort, sessionPort, outbox, settings, clock);
    public final AuthorizeReversalService authorizeReversal = new AuthorizeReversalService(
            unitOfWork, transactionPort, reversalPort, sessionPort, auditPort, saga, clock);
    public final ReversalReplyService replies =
            new ReversalReplyService(unitOfWork, reversalPort, processedEvents, saga, clock);
    public final SessionReplicaService replica = new SessionReplicaService(unitOfWork, sessionPort, processedEvents);
    public final RevokeSessionService revocations = new RevokeSessionService(revokedSessions, clock);
    public final ReceiptQueryService receipts = new ReceiptQueryService(transactionPort, hmac);
    public final SessionCashSummaryService summaries =
            new SessionCashSummaryService(sessionPort, transactionPort, settings);
    public final ListTransactionsService listing = new ListTransactionsService(transactionPort, reversalPort);
    public final OutstandingDuesService dues = new OutstandingDuesService(duesPort);

    public TillSession openSession(long openingCash) {
        TillSession session = TillSession.open(
                SessionId.random(), TELLER, "ST-01", new MoneyCents(openingCash), LocalDate.of(2026, 10, 1), now);
        sessions.put(session.id(), session);
        return session;
    }

    public static TransactionItem item(Purpose purpose, long amount) {
        UUID loanId = purpose.isLoan() ? UUID.randomUUID() : null;
        return new TransactionItem(UUID.randomUUID(), purpose, new MoneyCents(amount), loanId);
    }

    public static RecordCollectionUseCase.Command collection(TransactionItem... items) {
        long total = List.of(items).stream().mapToLong(i -> i.amount().value()).sum();
        return new RecordCollectionUseCase.Command(
                UUID.randomUUID(), TELLER, MEMBER, new MoneyCents(total), List.of(items));
    }

    public static RecordCollectionUseCase.Command collection(UUID key, TransactionItem... items) {
        var command = collection(items);
        return new RecordCollectionUseCase.Command(key, TELLER, MEMBER, command.cashReceived(), command.items());
    }

    public List<String> eventNames() {
        return events.stream().map(DomainEvent::name).toList();
    }
}

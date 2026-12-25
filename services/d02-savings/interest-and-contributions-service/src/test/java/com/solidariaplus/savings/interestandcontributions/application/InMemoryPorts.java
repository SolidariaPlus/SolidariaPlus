package com.solidariaplus.savings.interestandcontributions.application;

import com.solidariaplus.savings.interestandcontributions.application.port.output.AccrualPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ArrearsStatusPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ClosingBalancePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestRatePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MonthlyCreditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.PaymentPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ProcessedEventPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunMonitorPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RunPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.dues.ContributionPayment;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.DueSettlement;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import com.solidariaplus.savings.interestandcontributions.domain.interest.DailyAccrual;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import com.solidariaplus.savings.interestandcontributions.domain.interest.MonthlyCredit;
import com.solidariaplus.savings.interestandcontributions.domain.run.Run;
import com.solidariaplus.savings.interestandcontributions.domain.run.RunType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;

/** Every outbound port over maps; a failed transaction restores them, and events require a transaction. */
public final class InMemoryPorts {

    private final List<Map<Object, Object>> tables = new ArrayList<>();
    private int depth;

    public final Map<Object, Object> rates = table();
    public final Map<Object, Object> accruals = table();
    public final Map<Object, Object> credits = table();
    public final Map<Object, Object> dues = table();
    public final Map<Object, Object> payments = table();
    public final Map<Object, Object> allocations = table();
    public final Map<Object, Object> arrears = table();
    public final Map<Object, Object> members = table();
    public final Map<Object, Object> runs = table();
    public final Map<Object, Object> processed = table();
    public final Map<Object, Object> events = table();
    public final Map<Object, Object> audits = table();

    /** Effects outside the database: they survive a rollback. */
    public final List<MonthlyCredit> commands = new ArrayList<>();

    public final List<String> monitored = new ArrayList<>();
    public final List<String> pageTokens = new ArrayList<>();

    /** Closing balances by account; a page that starts after {@code failAfter} fails once. */
    public final TreeMap<UUID, ClosingBalancePort.ClosingBalance> balances = new TreeMap<>();

    public String failAfter;

    private Map<Object, Object> table() {
        Map<Object, Object> table = new LinkedHashMap<>();
        tables.add(table);
        return table;
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> values(Map<Object, Object> table) {
        return table.values().stream().map(value -> (T) value).toList();
    }

    public List<DomainEvent> events() {
        return values(events);
    }

    public List<AuditPort.Entry> audits() {
        return values(audits);
    }

    public List<Due> dues() {
        return values(dues);
    }

    public final TransactionPort transactions = new TransactionPort() {
        @Override
        public <T> T inTransaction(Supplier<T> work) {
            List<Map<Object, Object>> snapshot =
                    tables.stream().<Map<Object, Object>>map(LinkedHashMap::new).toList();
            depth++;
            try {
                return work.get();
            } catch (RuntimeException e) {
                for (int i = 0; i < tables.size(); i++) {
                    tables.get(i).clear();
                    tables.get(i).putAll(snapshot.get(i));
                }
                throw e;
            } finally {
                depth--;
            }
        }
    };

    public final OutboxPort outbox = published -> {
        if (depth == 0) {
            throw new IllegalStateException("Events are stored with the change that caused them");
        }
        published.forEach(event -> events.put(events.size(), event));
    };

    public final AuditPort audit = entry -> audits.put(audits.size(), entry);

    public final ProcessedEventPort processedEvents = eventId -> processed.putIfAbsent(eventId, true) == null;

    public final ClosingBalancePort closingBalances = (date, token, size) -> {
        pageTokens.add(token);
        if (failAfter != null && failAfter.equals(token)) {
            failAfter = null;
            throw new IllegalStateException("MS-03 is unavailable");
        }
        List<ClosingBalancePort.ClosingBalance> rest =
                List.copyOf((token == null ? balances : balances.tailMap(UUID.fromString(token), false)).values());
        List<ClosingBalancePort.ClosingBalance> page = rest.subList(0, Math.min(size, rest.size()));
        String next = rest.size() > size ? page.getLast().accountId().toString() : null;
        return new ClosingBalancePort.Page(page, next);
    };

    public final InterestRatePort ratePort = new InterestRatePort() {
        @Override
        public void save(InterestRate rate) {
            rates.put(rate.version(), rate);
        }

        @Override
        public List<InterestRate> findByProduct(String productCode) {
            return findAll().stream()
                    .filter(rate -> rate.productCode().equals(productCode))
                    .toList();
        }

        @Override
        public List<InterestRate> findAll() {
            return values(rates);
        }
    };

    public final AccrualPort accrualPort = new AccrualPort() {
        @Override
        public boolean saveIfAbsent(UUID runId, DailyAccrual accrual) {
            return accruals.putIfAbsent(accrual.accountId() + "/" + accrual.accrualDate(), accrual) == null;
        }

        @Override
        public List<AccountTotal> monthlyTotals(YearMonth month, UUID after, int size) {
            TreeMap<UUID, BigDecimal> totals = new TreeMap<>();
            InMemoryPorts.<DailyAccrual>values(accruals).stream()
                    .filter(a -> YearMonth.from(a.accrualDate()).equals(month))
                    .forEach(a -> totals.merge(a.accountId(), a.accruedCents(), BigDecimal::add));
            return (after == null ? totals : totals.tailMap(after, false))
                    .entrySet().stream()
                            .limit(size)
                            .map(e -> new AccountTotal(e.getKey(), e.getValue()))
                            .toList();
        }

        @Override
        public Total totalOfDate(LocalDate date) {
            return total(InMemoryPorts.<DailyAccrual>values(accruals).stream()
                    .filter(a -> a.accrualDate().equals(date))
                    .toList());
        }

        @Override
        public Total totalOfMonth(YearMonth month) {
            return total(InMemoryPorts.<DailyAccrual>values(accruals).stream()
                    .filter(a -> YearMonth.from(a.accrualDate()).equals(month))
                    .toList());
        }

        private Total total(List<DailyAccrual> selected) {
            return new Total(
                    selected.stream().map(DailyAccrual::accruedCents).reduce(BigDecimal.ZERO, BigDecimal::add),
                    (int) selected.stream()
                            .map(DailyAccrual::accountId)
                            .distinct()
                            .count());
        }
    };

    public final MonthlyCreditPort creditPort = new MonthlyCreditPort() {
        @Override
        public boolean saveIfAbsent(UUID runId, MonthlyCredit credit) {
            return credits.putIfAbsent(credit.accountId() + "/" + credit.periodMonth(), credit) == null;
        }

        @Override
        public MoneyCents totalOfMonth(YearMonth month) {
            return InMemoryPorts.<MonthlyCredit>values(credits).stream()
                    .filter(c -> c.periodMonth().equals(month))
                    .map(MonthlyCredit::amount)
                    .reduce(MoneyCents.ZERO, MoneyCents::plus);
        }
    };

    public final InterestCreditPort creditCommands = (credit, requestedAt) -> commands.add(credit);

    public final DuePort duePort = new DuePort() {
        @Override
        public boolean saveIfAbsent(UUID runId, Due due) {
            return dues.putIfAbsent(due.memberId() + "/" + due.type() + "/" + due.period(), due) == null;
        }

        @Override
        public List<Due> findByMemberForUpdate(UUID memberId) {
            return InMemoryPorts.<Due>values(dues).stream()
                    .filter(due -> due.memberId().equals(memberId))
                    .toList();
        }

        @Override
        public List<Due> findOutstanding(UUID memberId) {
            return findByMemberForUpdate(memberId).stream()
                    .filter(due -> !due.isPaid())
                    .toList();
        }

        @Override
        public void updateOutstanding(Due due) {
            dues.put(due.memberId() + "/" + due.type() + "/" + due.period(), due);
        }

        @Override
        public List<UUID> membersWithUnpaidDuesBefore(LocalDate date, UUID after, int size) {
            return InMemoryPorts.<Due>values(dues).stream()
                    .filter(due -> !due.isPaid() && due.dueDate().isBefore(date))
                    .map(Due::memberId)
                    .distinct()
                    .sorted()
                    .filter(id -> after == null || id.compareTo(after) > 0)
                    .limit(size)
                    .toList();
        }
    };

    public final PaymentPort paymentPort = new PaymentPort() {
        @Override
        public boolean saveIfAbsent(ContributionPayment payment) {
            return payments.putIfAbsent(payment.paymentId(), payment) == null;
        }

        @Override
        public Optional<ContributionPayment> findById(UUID paymentId) {
            return Optional.ofNullable((ContributionPayment) payments.get(paymentId));
        }

        @Override
        public void saveAllocations(List<DueSettlement> saved) {
            saved.forEach(a -> allocations.put(a.paymentId() + "/" + a.dueId(), a));
        }

        @Override
        public List<DueSettlement> findAllocations(UUID paymentId) {
            return InMemoryPorts.<DueSettlement>values(allocations).stream()
                    .filter(a -> a.paymentId().equals(paymentId))
                    .toList();
        }

        @Override
        public void markReversed(List<DueSettlement> reversed) {
            saveAllocations(reversed);
        }
    };

    public final ArrearsStatusPort arrearsPort = new ArrearsStatusPort() {
        @Override
        public Optional<ArrearsStatus> find(UUID memberId) {
            return Optional.ofNullable((ArrearsStatus) arrears.get(memberId));
        }

        @Override
        public void save(ArrearsStatus status) {
            arrears.put(status.memberId(), status);
        }
    };

    public final MemberReplicaPort memberPort = new MemberReplicaPort() {
        @Override
        public boolean exists(UUID memberId) {
            return members.containsKey(memberId);
        }

        @Override
        public void save(UUID memberId, boolean active, Instant occurredAt) {
            members.put(memberId, active);
        }

        @Override
        public List<UUID> activeMembers(UUID after, int size) {
            return members.entrySet().stream()
                    .filter(e -> (Boolean) e.getValue())
                    .map(e -> (UUID) e.getKey())
                    .sorted()
                    .filter(id -> after == null || id.compareTo(after) > 0)
                    .limit(size)
                    .toList();
        }
    };

    public final RunPort runPort = new RunPort() {
        @Override
        public Optional<Run> find(RunType type, String key) {
            return Optional.ofNullable((Run) runs.get(type + "/" + key));
        }

        @Override
        public void save(Run run) {
            runs.put(run.type() + "/" + run.key(), run);
        }
    };

    public final RunMonitorPort monitor = new RunMonitorPort() {
        @Override
        public void completed(Run run) {
            monitored.add("completed " + run.type());
        }

        @Override
        public void noEffect(Run run) {
            monitored.add("no effect " + run.type());
        }

        @Override
        public void failed(Run run, RuntimeException cause) {
            monitored.add("failed " + run.type());
        }

        @Override
        public void warning(String message) {
            monitored.add("warning " + message);
        }
    };
}

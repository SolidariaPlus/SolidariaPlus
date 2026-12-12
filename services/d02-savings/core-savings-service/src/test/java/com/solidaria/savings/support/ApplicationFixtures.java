package com.solidaria.savings.support;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Data shared by the unit tests of the application layer. */
public final class ApplicationFixtures {

    public static final String ACCOUNT = "11111111-1111-1111-1111-111111111111";
    public static final String MEMBER = "22222222-2222-2222-2222-222222222222";
    public static final Instant NOW = Instant.parse("2026-12-11T15:00:00Z");

    private ApplicationFixtures() {}

    /** History of an account that was opened with the given balance. */
    public static List<DomainEvent> history(long openingCents) {
        return List.of(new AccountOpenedEvent(
                ACCOUNT, MEMBER, MoneyCents.of(openingCents), "USD", NOW.minusSeconds(3_600), AccountStatus.ACTIVE));
    }

    /** Limits that never get in the way: a high RESU threshold and no cap activation. */
    public static RegulatoryParameterSet relaxedParameters() {
        return new RegulatoryParameterSet(
                "test",
                MoneyCents.of(10_000_000_000L),
                new BigDecimal("5.00"),
                MoneyCents.of(1_000_000_000L),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
    }

    /** 5 % cap active from the first cent, RESU threshold of 1,000,000.00. */
    public static RegulatoryParameterSet strictParameters() {
        return new RegulatoryParameterSet(
                "test",
                MoneyCents.of(100_000_000L),
                new BigDecimal("5.00"),
                MoneyCents.of(0),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
    }

    public static MemberEligibilitySnapshot eligible() {
        return new MemberEligibilitySnapshot(MEMBER, true, 1);
    }

    /** In-memory idempotency store with the 7-day expiry the record itself carries. */
    public static final class InMemoryIdempotencyStore implements IdempotencyStorePort {

        private final Map<String, IdempotencyRecord> records = new HashMap<>();

        @Override
        public boolean exists(String key) {
            return records.containsKey(key);
        }

        @Override
        public Optional<IdempotencyRecord> get(String key) {
            return Optional.ofNullable(records.get(key));
        }

        @Override
        public void save(String key, IdempotencyRecord record) {
            records.putIfAbsent(key, record);
        }

        public int size() {
            return records.size();
        }
    }
}

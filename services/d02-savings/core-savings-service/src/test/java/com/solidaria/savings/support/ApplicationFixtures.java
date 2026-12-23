package com.solidaria.savings.support;

import com.solidaria.savings.application.IdempotencyRecord;
import com.solidaria.savings.application.port.output.IdempotencyStorePort;
import com.solidaria.savings.application.port.output.RegulatoryParameterPort;
import com.solidaria.savings.domain.AccountStatus;
import com.solidaria.savings.domain.MemberEligibilitySnapshot;
import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import com.solidaria.savings.domain.event.AccountOpenedEvent;
import com.solidaria.savings.domain.event.DomainEvent;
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

    /** RESU 10,000.00, 5 % cap that starts at 100,000.00 of deposits, no minimum balance. */
    public static final RegulatoryParameterSet PARAMETERS = new RegulatoryParameterSet(1, 1_000_000, 5, 10_000_000, 0);

    private ApplicationFixtures() {}

    public static RegulatoryParameterPort parameters() {
        return () -> PARAMETERS;
    }

    /** History of an account that was opened with the given balance. */
    public static List<DomainEvent> history(long openingCents) {
        return List.of(new AccountOpenedEvent(
                ACCOUNT, MEMBER, MoneyCents.of(openingCents), "USD", NOW.minusSeconds(3_600), AccountStatus.ACTIVE));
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

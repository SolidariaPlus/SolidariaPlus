package com.solidariaplus.savings.interestandcontributions.domain.dues;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DuesTest {

    private static final UUID MEMBER = UUID.randomUUID();
    private static final LocalDate DATE = LocalDate.of(2027, 1, 15);
    private static final MoneyCents TWENTY = MoneyCents.of(2_000);

    private static Due due(int month) {
        return Due.ordinary(
                UUID.randomUUID(), MEMBER, YearMonth.of(2027, month), TWENTY, LocalDate.of(2027, month, 15));
    }

    @Test
    void settlesOldestFirstAndAllowsPartialPayment() {
        Due january = due(1);
        Due february = due(2);

        Settlement settlement =
                SettlementPolicy.settle(UUID.randomUUID(), MoneyCents.of(3_000), List.of(february, january));

        assertThat(settlement.dues()).extracting(Due::dueId).containsExactly(january.dueId(), february.dueId());
        assertThat(settlement.dues().get(0).isPaid()).isTrue();
        assertThat(settlement.dues().get(1).outstanding()).isEqualTo(MoneyCents.of(1_000));
        assertThat(settlement.unapplied()).isEqualTo(MoneyCents.ZERO);
    }

    @Test
    void keepsWhatNoDueAbsorbsAndSkipsPaidOnes() {
        Due paid = due(1).pay(TWENTY);
        Due open = due(2);

        Settlement settlement = SettlementPolicy.settle(UUID.randomUUID(), MoneyCents.of(5_000), List.of(paid, open));

        assertThat(settlement.allocations())
                .singleElement()
                .satisfies(a -> assertThat(a.dueId()).isEqualTo(open.dueId()));
        assertThat(settlement.unapplied()).isEqualTo(MoneyCents.of(3_000));
    }

    @Test
    void stopsWhenThePaymentIsUsedUp() {
        Settlement settlement = SettlementPolicy.settle(UUID.randomUUID(), TWENTY, List.of(due(1), due(2)));

        assertThat(settlement.dues()).hasSize(1);
    }

    @Test
    void aReversalRestoresTheDuesOnce() {
        List<Due> before = List.of(due(1), due(2));
        Settlement paid = SettlementPolicy.settle(UUID.randomUUID(), MoneyCents.of(3_000), before);

        Settlement reversal = SettlementPolicy.reverse(paid.allocations(), paid.dues(), Instant.EPOCH);
        Settlement repeated = SettlementPolicy.reverse(reversal.allocations(), reversal.dues(), Instant.EPOCH);

        assertThat(reversal.dues()).containsExactlyElementsOf(before);
        assertThat(reversal.allocations()).allMatch(DueSettlement::isReversed);
        assertThat(repeated.dues()).isEmpty();
        assertThat(repeated.allocations()).isEmpty();
    }

    @Test
    void aReversalNeedsTheSettledDues() {
        DueSettlement allocation = new DueSettlement(UUID.randomUUID(), UUID.randomUUID(), TWENTY, null);

        assertThatThrownBy(() -> SettlementPolicy.reverse(List.of(allocation), List.of(), Instant.EPOCH))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void anExtraordinaryDueKeepsItsMinutes() {
        MinutesReference minutes = new MinutesReference("ASM-2027/001", DATE);
        Due due = Due.extraordinary(UUID.randomUUID(), MEMBER, TWENTY, DATE, minutes);

        assertThat(due.type()).isEqualTo(DueType.EXTRAORDINARY);
        assertThat(due.period()).isEqualTo("ASM-2027/001");
        assertThat(due.minutes()).isEqualTo(minutes);
        minutes.requireNotAfter(DATE);
        assertThatThrownBy(() -> minutes.requireNotAfter(DATE.minusDays(1))).isInstanceOf(DomainException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "asm-1", "ASSEMBLY", "-1", "A1234567890123456789012345678901"})
    void rejectsABadlyFormattedMinutesNumber(String number) {
        assertThatThrownBy(() -> new MinutesReference(number, DATE))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        e -> assertThat(e.code()).isEqualTo(DomainException.Code.INVALID_MINUTES_REFERENCE));
    }

    @Test
    void enforcesTheInvariantsOfADue() {
        UUID id = UUID.randomUUID();
        MoneyCents more = MoneyCents.of(2_001);
        MinutesReference minutes = new MinutesReference("1", DATE);

        assertThatThrownBy(() -> new MinutesReference("1", null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Due(id, MEMBER, DueType.ORDINARY, "2027-01", DATE, TWENTY, more, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() ->
                        new Due(id, MEMBER, DueType.ORDINARY, "2027-01", DATE, MoneyCents.ZERO, MoneyCents.ZERO, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Due(id, MEMBER, DueType.EXTRAORDINARY, "1", DATE, TWENTY, TWENTY, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Due(id, MEMBER, DueType.ORDINARY, "2027-01", DATE, TWENTY, TWENTY, minutes))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> due(1).pay(more)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> due(1).restore(TWENTY)).isInstanceOf(DomainException.class);
    }
}

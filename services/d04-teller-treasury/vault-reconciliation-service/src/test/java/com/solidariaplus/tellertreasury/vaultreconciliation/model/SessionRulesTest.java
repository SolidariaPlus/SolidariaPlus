package com.solidariaplus.tellertreasury.vaultreconciliation.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessionRulesTest {

    @Test
    void addsTheCashReceivedAndSubtractsTheCashPaidOut() {
        TillSession session =
                TillSession.open("teller", "ST-01", count(100, 10), LocalDate.of(2026, 11, 13), Instant.EPOCH);

        session.apply(500);
        session.apply(-200);

        assertThat(session.expectedCashCents()).isEqualTo(1_300);
    }

    @Test
    void takesTheFigureOfTheTellerWindowOnlyWhenItDiverges() {
        TillSession session =
                TillSession.open("teller", "ST-01", count(100, 10), LocalDate.of(2026, 11, 13), Instant.EPOCH);
        session.apply(500);

        assertThat(session.reconcileWith(500)).isFalse();
        assertThat(session.reconcileWith(700)).isTrue();
        assertThat(session.expectedCashCents()).isEqualTo(1_700);
    }

    private static final Instant NOW = Instant.parse("2026-12-31T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-31");

    private static CashCount count(long valueCents, int quantity) {
        return CashCount.of(List.of(new CashCount.Line(valueCents, quantity)));
    }

    private static TillSession openWith(CashCount count) {
        return TillSession.open("teller-a", "ST-01", count, TODAY, NOW);
    }

    private static BusinessRuleException.Code codeOf(Throwable thrown) {
        return ((BusinessRuleException) thrown).code();
    }

    @Test
    void totalsTheCountByDenomination() {
        CashCount count = CashCount.of(List.of(new CashCount.Line(2_000, 3), new CashCount.Line(25, 4)));

        assertThat(count.total()).isEqualTo(6_100);
    }

    @Test
    void rejectsUnknownRepeatedOrNegativeDenominations() {
        assertThatThrownBy(() -> count(300, 1))
                .extracting(SessionRulesTest::codeOf)
                .isEqualTo(BusinessRuleException.Code.INVALID_COUNT);
        assertThatThrownBy(() -> count(100, -1)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> CashCount.of(List.of(new CashCount.Line(100, 1), new CashCount.Line(100, 2))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void expectsTheOpeningCashWhileNothingElseHappens() {
        TillSession session = openWith(count(10_000, 1));

        assertThat(session.status()).isEqualTo(SessionStatus.OPEN);
        assertThat(session.openingCashCents()).isEqualTo(10_000);
        assertThat(session.expectedCashCents()).isEqualTo(10_000);
    }

    @Test
    void reconcilesACountEqualToTheExpectedCash() {
        TillSession session = openWith(count(2_000, 32));

        assertThat(session.close(count(2_000, 32), null, NOW)).isEmpty();
        assertThat(session.status()).isEqualTo(SessionStatus.RECONCILED);
        assertThat(session.differenceCents()).isZero();
    }

    @Test
    void recordsAShortageOrAnOverageWithItsJustification() {
        SessionDifference shortage = openWith(count(100, 10))
                .close(count(100, 9), "a coin fell", NOW)
                .orElseThrow();
        SessionDifference overage = openWith(count(100, 10))
                .close(count(100, 12), "found bills", NOW)
                .orElseThrow();

        assertThat(shortage.type()).isEqualTo(DifferenceType.SHORTAGE);
        assertThat(shortage.amountCents()).isEqualTo(100);
        assertThat(overage.type()).isEqualTo(DifferenceType.OVERAGE);
        assertThat(overage.amountCents()).isEqualTo(200);
    }

    @Test
    void requiresAJustificationForADifference() {
        TillSession session = openWith(count(100, 10));

        assertThatThrownBy(() -> session.close(count(100, 9), "  ", NOW))
                .extracting(SessionRulesTest::codeOf)
                .isEqualTo(BusinessRuleException.Code.JUSTIFICATION_REQUIRED);
        assertThat(session.status()).isEqualTo(SessionStatus.OPEN);
    }

    @Test
    void closesOnlyOnce() {
        TillSession session = openWith(count(100, 1));
        session.close(count(100, 1), null, NOW);

        assertThatThrownBy(() -> session.close(count(100, 1), null, NOW))
                .extracting(SessionRulesTest::codeOf)
                .isEqualTo(BusinessRuleException.Code.SESSION_NOT_OPEN);
    }

    @Test
    void neverLeavesTheVaultBelowZero() {
        Vault vault = new Vault(UUID.randomUUID(), "Main", 500, NOW);

        assertThatThrownBy(() -> vault.move(-501, MovementReason.SESSION_OPENED, UUID.randomUUID(), TODAY, NOW))
                .extracting(SessionRulesTest::codeOf)
                .isEqualTo(BusinessRuleException.Code.INSUFFICIENT_VAULT_FUNDS);
        VaultMovement movement = vault.move(-500, MovementReason.SESSION_OPENED, UUID.randomUUID(), TODAY, NOW);
        assertThat(vault.balanceCents()).isZero();
        assertThat(movement.balanceAfterCents()).isZero();
    }

    @Test
    void makesTimeOrderedIdentifiers() {
        UUID first = Uuid7.next(NOW);
        UUID later = Uuid7.next(NOW.plusMillis(1));

        assertThat(first.version()).isEqualTo(7);
        assertThat(first.variant()).isEqualTo(2);
        assertThat(first.toString()).isLessThan(later.toString());
    }
}

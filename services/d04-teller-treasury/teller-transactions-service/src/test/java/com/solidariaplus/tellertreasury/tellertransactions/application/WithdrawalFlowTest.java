package com.solidariaplus.tellertreasury.tellertransactions.application;

import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.MEMBER;
import static com.solidariaplus.tellertreasury.tellertransactions.application.TellerWorld.TELLER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordWithdrawalUseCase.Command;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionStatus;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalAuthorization;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WithdrawalFlowTest {

    private final TellerWorld world = new TellerWorld();

    private Command withCode(long amount, String code) {
        return new Command(
                UUID.randomUUID(), TELLER, MEMBER, new MoneyCents(amount), WithdrawalAuthorization.of(code, null));
    }

    private String issue() {
        return world.withdrawalCodes.issue(MEMBER).code().value();
    }

    private static String wrong(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }

    @Test
    void paysOutWithTheCodeOfTheMemberOnlyOnce() {
        world.openSession(8000);
        String code = issue();
        Command command = withCode(3000, code);

        Transaction receipt = world.withdrawals.record(command);

        assertThat(receipt.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(receipt.authorizationNote()).contains("WITHDRAWAL_CODE");
        assertThat(world.withdrawals.record(command).id()).isEqualTo(receipt.id());
        assertThatThrownBy(() -> world.withdrawals.record(withCode(100, code)))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_WITHDRAWAL_CODE_INVALID);
    }

    @Test
    void repeatingAnUnansweredWithdrawalSendsItWithoutSpendingAnotherCode() {
        world.openSession(8000);
        Command command = withCode(3000, issue());
        world.answer = new SavingsAccountPort.Outcome.NoAnswer();
        world.withdrawals.record(command);
        world.answer = null;

        Transaction settled = world.withdrawals.record(command);

        assertThat(settled.status()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(world.transactions).hasSize(1);
    }

    @Test
    void locksTheMemberAfterThreeWrongCodesAndAuditsIt() {
        world.openSession(8000);
        String code = issue();

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> world.withdrawals.record(withCode(100, wrong(code))))
                    .isInstanceOf(DomainException.class);
        }

        assertThat(world.audit).extracting("action").containsExactly("WITHDRAWAL_CODE_LOCKED");
        assertThatThrownBy(() -> world.withdrawals.record(withCode(100, code)))
                .extracting("code")
                .isEqualTo(DomainException.Code.RATE_LIMITED);
        assertThatThrownBy(this::issue).extracting("code").isEqualTo(DomainException.Code.RATE_LIMITED);
        world.now = world.now.plusSeconds(901);
        assertThat(issue()).hasSize(6);
    }

    @Test
    void keepsTheCodeWhenTheCashIsNotEnough() {
        world.openSession(8000);
        String code = issue();

        assertThatThrownBy(() -> world.withdrawals.record(withCode(10000, code)))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_SESSION_CASH_INSUFFICIENT);
        assertThat(world.withdrawals.record(withCode(8000, code)).status()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void acceptsAnAttestationAndEnforcesTheLimit() {
        world.openSession(90000);
        var attestation = WithdrawalAuthorization.of(null, "Member signed at the window");

        assertThatThrownBy(() -> world.withdrawals.record(
                        new Command(UUID.randomUUID(), TELLER, MEMBER, new MoneyCents(50001), attestation)))
                .extracting("code")
                .isEqualTo(DomainException.Code.TELLER_SINGLE_OPERATION_LIMIT_EXCEEDED);
        assertThat(world.withdrawals
                        .record(new Command(UUID.randomUUID(), TELLER, MEMBER, new MoneyCents(10), attestation))
                        .authorizationNote())
                .contains("Member signed at the window");
    }

    @Test
    void reportsInsufficientFundsOfTheAccount() {
        world.openSession(8000);
        world.answer = new SavingsAccountPort.Outcome.Rejected("INSUFFICIENT_FUNDS");

        assertThatThrownBy(() -> world.withdrawals.record(withCode(100, issue())))
                .extracting("code")
                .isEqualTo(DomainException.Code.INSUFFICIENT_FUNDS);
    }
}

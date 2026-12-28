package com.solidariaplus.tellertreasury.tellertransactions.application.command;

import com.solidariaplus.tellertreasury.tellertransactions.application.TellerSettings;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordWithdrawalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItems;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalAuthorization;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public final class WithdrawalService implements RecordWithdrawalUseCase {

    private static final String BY_CODE = "WITHDRAWAL_CODE";

    private final CashOperationRecorder recorder;
    private final WithdrawalCodeService codes;
    private final TellerSettings settings;

    public WithdrawalService(CashOperationRecorder recorder, WithdrawalCodeService codes, TellerSettings settings) {
        this.recorder = recorder;
        this.codes = codes;
        this.settings = settings;
    }

    @Override
    public Transaction record(Command command) {
        CashOperationRecorder.Request request = request(command);
        Optional<Transaction> recorded = recorder.replay(request);
        if (recorded.isPresent()) {
            return recorded.get();
        }
        MoneyCents amount = command.amount();
        settings.cashLimit().ensureWithinLimit(amount);
        Consumer<TillSession> enoughCash = session -> recorder.cashOf(session).ensureCanPayOut(amount);
        if (command.authorization() instanceof WithdrawalAuthorization.Code byCode) {
            // Before the code, so that a lack of cash does not spend it
            recorder.check(command.teller(), enoughCash);
            codes.consume(command.memberId(), byCode.code(), command.teller());
        }
        return recorder.record(request, enoughCash);
    }

    private static CashOperationRecorder.Request request(Command command) {
        String note = command.authorization() instanceof WithdrawalAuthorization.Attestation attested
                ? attested.statement()
                : BY_CODE;
        return new CashOperationRecorder.Request(
                command.idempotencyKey(),
                command.teller(),
                command.memberId(),
                TransactionItems.withdrawal(UUID.randomUUID(), command.amount()),
                note);
    }
}

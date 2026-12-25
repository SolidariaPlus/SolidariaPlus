package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.in.ReversePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.OutboxPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.PaymentPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ProcessedEventPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.dues.ContributionPayment;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Settlement;
import com.solidariaplus.savings.interestandcontributions.domain.dues.SettlementPolicy;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Restores the dues of a reversed collection and answers MS-08 (RF-04-09). */
public class ReversePaymentService implements ReversePaymentUseCase {

    static final String PAYMENT_NOT_FOUND = "PAYMENT_NOT_FOUND";

    private final ProcessedEventPort processed;
    private final DuePort dues;
    private final PaymentPort payments;
    private final ArrearsUpdater arrears;
    private final OutboxPort outbox;
    private final TransactionPort transactions;
    private final Auditor auditor;
    private final Clock clock;

    public ReversePaymentService(
            ProcessedEventPort processed,
            DuePort dues,
            PaymentPort payments,
            ArrearsUpdater arrears,
            OutboxPort outbox,
            TransactionPort transactions,
            AuditPort audit,
            Clock clock) {
        this.processed = processed;
        this.dues = dues;
        this.payments = payments;
        this.arrears = arrears;
        this.outbox = outbox;
        this.transactions = transactions;
        this.auditor = new Auditor(audit, clock);
        this.clock = clock;
    }

    @Override
    public void reverse(Command command) {
        transactions.run(() -> apply(command));
    }

    private void apply(Command command) {
        if (!processed.markProcessed(command.eventId())) {
            return;
        }
        Optional<ContributionPayment> payment = payments.findById(command.paymentId());
        if (payment.isEmpty()) {
            answer(command, PAYMENT_NOT_FOUND);
            return;
        }
        UUID memberId = payment.get().memberId();
        List<Due> memberDues = dues.findByMemberForUpdate(memberId);
        Settlement reversal =
                SettlementPolicy.reverse(payments.findAllocations(command.paymentId()), memberDues, clock.instant());
        reversal.dues().forEach(dues::updateOutstanding);
        payments.markReversed(reversal.allocations());
        arrears.update(memberId);
        answer(command, null);
        auditor.system(
                "REVERSE_CONTRIBUTION_PAYMENT",
                "CONTRIBUTION_PAYMENT",
                command.paymentId().toString(),
                payment.get().amount().cents());
    }

    private void answer(Command command, String errorCode) {
        outbox.publish(List.of(new DomainEvent.PaymentReversalCompleted(
                command.reversalId(),
                command.transactionId(),
                command.paymentId(),
                errorCode == null,
                errorCode,
                clock.instant())));
    }
}

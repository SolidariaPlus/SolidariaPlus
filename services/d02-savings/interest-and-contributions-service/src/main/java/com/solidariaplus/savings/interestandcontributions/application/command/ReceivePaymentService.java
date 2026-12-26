package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.in.ReceivePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.PaymentPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ProcessedEventPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.dues.ContributionPayment;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Settlement;
import com.solidariaplus.savings.interestandcontributions.domain.dues.SettlementPolicy;
import java.time.Clock;

/** Applies a collection of MS-08 to the oldest dues, once per event and payment (RF-04-08). */
public class ReceivePaymentService implements ReceivePaymentUseCase {

    private final ProcessedEventPort processed;
    private final MemberReplicaPort members;
    private final DuePort dues;
    private final PaymentPort payments;
    private final ArrearsUpdater arrears;
    private final TransactionPort transactions;
    private final Auditor auditor;

    public ReceivePaymentService(
            ProcessedEventPort processed,
            MemberReplicaPort members,
            DuePort dues,
            PaymentPort payments,
            ArrearsUpdater arrears,
            TransactionPort transactions,
            AuditPort audit,
            Clock clock) {
        this.processed = processed;
        this.members = members;
        this.dues = dues;
        this.payments = payments;
        this.arrears = arrears;
        this.transactions = transactions;
        this.auditor = new Auditor(audit, clock);
    }

    @Override
    public void receive(Command command) {
        transactions.run(() -> apply(command));
    }

    private void apply(Command command) {
        if (!processed.markProcessed(command.eventId())) {
            return;
        }
        // The replica may lag behind MS-01: failing sends the event to retry and then to the DLT.
        if (!members.exists(command.memberId())) {
            throw new DomainException(DomainException.Code.MEMBER_NOT_FOUND, "Unknown member " + command.memberId());
        }
        Settlement settlement = SettlementPolicy.settle(
                command.paymentId(), command.amount(), dues.findByMemberForUpdate(command.memberId()));
        ContributionPayment payment = new ContributionPayment(
                command.paymentId(),
                command.transactionId(),
                command.memberId(),
                command.amount(),
                settlement.unapplied(),
                command.occurredAt());
        if (!payments.saveIfAbsent(payment)) {
            return;
        }
        settlement.dues().forEach(dues::updateOutstanding);
        payments.saveAllocations(settlement.allocations());
        arrears.update(command.memberId());
        auditor.system(
                "RECEIVE_CONTRIBUTION_PAYMENT",
                "CONTRIBUTION_PAYMENT",
                command.paymentId().toString(),
                command.amount().cents());
    }
}

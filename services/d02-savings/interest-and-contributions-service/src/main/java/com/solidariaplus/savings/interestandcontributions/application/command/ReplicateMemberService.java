package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.port.in.ReplicateMemberUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ProcessedEventPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import java.time.Instant;
import java.util.UUID;

public class ReplicateMemberService implements ReplicateMemberUseCase {

    private final ProcessedEventPort processed;
    private final MemberReplicaPort members;
    private final TransactionPort transactions;

    public ReplicateMemberService(
            ProcessedEventPort processed, MemberReplicaPort members, TransactionPort transactions) {
        this.processed = processed;
        this.members = members;
        this.transactions = transactions;
    }

    @Override
    public void replicate(String eventId, UUID memberId, boolean active, Instant occurredAt) {
        transactions.run(() -> {
            if (processed.markProcessed(eventId)) {
                members.save(memberId, active, occurredAt);
            }
        });
    }
}

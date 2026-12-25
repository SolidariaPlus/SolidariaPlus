package com.solidariaplus.savings.interestandcontributions.application.query;

import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ArrearsStatusPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.DuePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.MemberReplicaPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.SettlementPolicy;
import java.util.List;
import java.util.UUID;

/** Outstanding dues of one member; the adapters decide who may ask (RF-04-11, RF-04-12). */
public class MemberDuesService implements GetMemberDuesUseCase {

    private final MemberReplicaPort members;
    private final DuePort dues;
    private final ArrearsStatusPort arrears;
    private final TransactionPort transactions;

    public MemberDuesService(
            MemberReplicaPort members, DuePort dues, ArrearsStatusPort arrears, TransactionPort transactions) {
        this.members = members;
        this.dues = dues;
        this.arrears = arrears;
        this.transactions = transactions;
    }

    @Override
    public MemberDues get(UUID memberId) {
        return transactions.inTransaction(() -> {
            if (!members.exists(memberId)) {
                throw new DomainException(DomainException.Code.MEMBER_NOT_FOUND, "Unknown member " + memberId);
            }
            List<Due> outstanding = dues.findOutstanding(memberId).stream()
                    .sorted(SettlementPolicy.OLDEST_FIRST)
                    .toList();
            MoneyCents total = outstanding.stream().map(Due::outstanding).reduce(MoneyCents.ZERO, MoneyCents::plus);
            return new MemberDues(
                    outstanding, total, arrears.find(memberId).orElseGet(() -> ArrearsStatus.clear(memberId)));
        });
    }
}

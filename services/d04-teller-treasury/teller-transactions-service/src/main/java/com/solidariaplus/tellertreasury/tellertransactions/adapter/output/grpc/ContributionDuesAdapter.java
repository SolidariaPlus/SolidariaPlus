package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.grpc;

import com.solidariaplus.savings.interestandcontributions.contract.v1.ContributionsServiceGrpc;
import com.solidariaplus.savings.interestandcontributions.contract.v1.GetOutstandingDuesRequest;
import com.solidariaplus.savings.interestandcontributions.contract.v1.OutstandingDue;
import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

/** Read-only dues of MS-04 for the teller window (RF-04-11). */
@Component
@OutboundAdapter
public class ContributionDuesAdapter implements ContributionDuesPort {

    private final ContributionsServiceGrpc.ContributionsServiceBlockingStub stub;
    private final CallCredentialsHeaders credentials;
    private final Duration deadline;

    public ContributionDuesAdapter(
            GrpcChannelFactory channels,
            CallCredentialsHeaders credentials,
            @Value("${solidaria.teller.display.deadline:2s}") Duration deadline) {
        this.stub = ContributionsServiceGrpc.newBlockingStub(channels.createChannel("contributions"));
        this.credentials = credentials;
        this.deadline = deadline;
    }

    @Override
    public OutstandingDues outstanding(MemberId memberId) {
        GetOutstandingDuesRequest request = GetOutstandingDuesRequest.newBuilder()
                .setMemberId(memberId.value().toString())
                .build();
        try {
            var response = credentials.prepare(stub, deadline).getOutstandingDues(request);
            return new OutstandingDues(
                    memberId,
                    response.getDuesList().stream()
                            .map(ContributionDuesAdapter::due)
                            .toList(),
                    new MoneyCents(response.getTotalOutstandingCents()));
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                throw new DomainException(DomainException.Code.NOT_FOUND, "Member not found");
            }
            throw new DomainException(
                    DomainException.Code.DEPENDENCY_UNAVAILABLE, "The dues cannot be shown right now");
        }
    }

    private static Due due(OutstandingDue due) {
        return new Due(
                UUID.fromString(due.getDueId()),
                due.getDueType().name().replaceFirst("^DUE_TYPE_", ""),
                due.getPeriod(),
                LocalDate.parse(due.getDueDate()),
                new MoneyCents(due.getOutstandingCents()));
    }
}

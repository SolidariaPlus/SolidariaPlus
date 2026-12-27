package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.grpc;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.LoanPayablePort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import ec.solidariaplus.loans.portfolio.contract.v1.GetAmountPayableRequest;
import ec.solidariaplus.loans.portfolio.contract.v1.PortfolioServiceGrpc;
import io.grpc.StatusRuntimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

/** Read-only amounts payable of MS-07, which is not deployed yet. */
@Component
@OutboundAdapter
public class LoanPayableAdapter implements LoanPayablePort {

    private static final Logger LOG = LoggerFactory.getLogger(LoanPayableAdapter.class);

    private final PortfolioServiceGrpc.PortfolioServiceBlockingStub stub;
    private final CallCredentialsHeaders credentials;
    private final Duration deadline;

    public LoanPayableAdapter(
            GrpcChannelFactory channels,
            CallCredentialsHeaders credentials,
            @Value("${solidaria.teller.display.deadline:2s}") Duration deadline) {
        this.stub = PortfolioServiceGrpc.newBlockingStub(channels.createChannel("portfolio"));
        this.credentials = credentials;
        this.deadline = deadline;
    }

    @Override
    public Optional<List<LoanPayable>> amountPayable(MemberId memberId) {
        GetAmountPayableRequest request = GetAmountPayableRequest.newBuilder()
                .setMemberId(memberId.value().toString())
                .build();
        try {
            return Optional.of(credentials.prepare(stub, deadline).getAmountPayable(request).getLoansList().stream()
                    .map(loan -> new LoanPayable(
                            UUID.fromString(loan.getLoanId()),
                            new MoneyCents(loan.getPayableTodayCents()),
                            new MoneyCents(loan.getPayoffCents()),
                            loan.getNextDueDate().isEmpty() ? null : LocalDate.parse(loan.getNextDueDate()),
                            loan.getDaysPastDue()))
                    .toList());
        } catch (StatusRuntimeException e) {
            LOG.warn("MS-07 did not answer: {}", e.getStatus().getCode());
            return Optional.empty();
        }
    }
}

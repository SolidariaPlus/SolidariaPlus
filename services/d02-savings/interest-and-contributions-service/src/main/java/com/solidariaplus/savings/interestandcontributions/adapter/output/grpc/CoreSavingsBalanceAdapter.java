package com.solidariaplus.savings.interestandcontributions.adapter.output.grpc;

import com.solidaria.savings.contract.v1.CoreSavingsQueryServiceGrpc;
import com.solidaria.savings.contract.v1.ListClosingBalancesRequest;
import com.solidaria.savings.contract.v1.ListClosingBalancesResponse;
import com.solidariaplus.savings.interestandcontributions.adapter.config.M2mTokenProvider;
import com.solidariaplus.savings.interestandcontributions.adapter.config.PersistenceAdapter;
import com.solidariaplus.savings.interestandcontributions.application.port.output.ClosingBalancePort;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

/** Closing balances of MS-03, with a deadline and retries of the transient failures (ADR-011). */
@Component
@PersistenceAdapter
public class CoreSavingsBalanceAdapter implements ClosingBalancePort {

    private static final Metadata.Key<String> AUTHORIZATION =
            Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);
    private static final Set<Status.Code> TRANSIENT =
            Set.of(Status.Code.UNAVAILABLE, Status.Code.DEADLINE_EXCEEDED, Status.Code.RESOURCE_EXHAUSTED);
    private static final int ATTEMPTS = 3;

    private final CoreSavingsQueryServiceGrpc.CoreSavingsQueryServiceBlockingStub stub;
    private final M2mTokenProvider token;
    private final Duration deadline;
    private final Duration backoff;

    public CoreSavingsBalanceAdapter(
            GrpcChannelFactory channels,
            M2mTokenProvider token,
            @Value("${solidaria.contributions.core-savings.deadline:5s}") Duration deadline,
            @Value("${solidaria.contributions.core-savings.backoff:500ms}") Duration backoff) {
        this.stub = CoreSavingsQueryServiceGrpc.newBlockingStub(channels.createChannel("core-savings"));
        this.token = token;
        this.deadline = deadline;
        this.backoff = backoff;
    }

    @Override
    public Page page(LocalDate businessDate, String pageToken, int size) {
        ListClosingBalancesRequest request = ListClosingBalancesRequest.newBuilder()
                .setBusinessDate(businessDate.toString())
                .setPageSize(size)
                .setPageToken(pageToken == null ? "" : pageToken)
                .build();
        ListClosingBalancesResponse response = call(request);
        if (response.hasError()) {
            throw new IllegalStateException(
                    "MS-03 rejected the request: " + response.getError().getMessage());
        }
        return new Page(
                response.getBalancesList().stream()
                        .map(balance -> new ClosingBalance(
                                UUID.fromString(balance.getAccountId()),
                                UUID.fromString(balance.getMemberId()),
                                MoneyCents.of(balance.getBalance().getMinorUnits())))
                        .toList(),
                response.getNextPageToken().isEmpty() ? null : response.getNextPageToken());
    }

    private ListClosingBalancesResponse call(ListClosingBalancesRequest request) {
        for (int attempt = 1; ; attempt++) {
            Metadata headers = new Metadata();
            headers.put(AUTHORIZATION, "Bearer " + token.getPassword());
            try {
                return stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                        .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                        .listClosingBalances(request);
            } catch (StatusRuntimeException e) {
                if (attempt == ATTEMPTS || !TRANSIENT.contains(e.getStatus().getCode())) {
                    throw e;
                }
                pause(backoff.multipliedBy(attempt));
            }
        }
    }

    private static void pause(Duration time) {
        try {
            Thread.sleep(time);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying MS-03", e);
        }
    }
}

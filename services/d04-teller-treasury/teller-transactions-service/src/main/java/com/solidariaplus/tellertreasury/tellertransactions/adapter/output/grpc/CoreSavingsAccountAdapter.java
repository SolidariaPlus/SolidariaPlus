package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.grpc;

import com.google.protobuf.Any;
import com.google.protobuf.InvalidProtocolBufferException;
import com.solidaria.savings.contract.v1.CommandMetadata;
import com.solidaria.savings.contract.v1.CoreSavingsCommandServiceGrpc;
import com.solidaria.savings.contract.v1.CreditAccountRequest;
import com.solidaria.savings.contract.v1.DebitAccountRequest;
import com.solidaria.savings.contract.v1.ErrorDetail;
import com.solidaria.savings.contract.v1.GetMovementByIdempotencyKeyRequest;
import com.solidaria.savings.contract.v1.Money;
import com.solidaria.savings.contract.v1.MovementResult;
import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.SavingsAccountPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Direction;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.protobuf.StatusProto;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Commands of MS-03. A business rejection is the only answer that says nothing was moved; a timeout, an open circuit
 * or any other failure is {@code NoAnswer}, which the resolver settles later by the idempotency key (ADR-023).
 */
@Component
@OutboundAdapter
public class CoreSavingsAccountAdapter implements SavingsAccountPort {

    private static final Logger LOG = LoggerFactory.getLogger(CoreSavingsAccountAdapter.class);
    private static final Set<Status.Code> REJECTIONS = Set.of(
            Status.Code.FAILED_PRECONDITION,
            Status.Code.NOT_FOUND,
            Status.Code.PERMISSION_DENIED,
            Status.Code.INVALID_ARGUMENT);
    private static final String SERVICE = "teller-transactions-service";

    private final CoreSavingsCommandServiceGrpc.CoreSavingsCommandServiceBlockingStub stub;
    private final CallCredentialsHeaders credentials;
    private final CircuitBreaker breaker;
    private final Duration deadline;

    public CoreSavingsAccountAdapter(
            GrpcChannelFactory channels,
            CallCredentialsHeaders credentials,
            CircuitBreakerRegistry breakers,
            @Value("${solidaria.teller.core-savings.deadline:30s}") Duration deadline) {
        this.stub = CoreSavingsCommandServiceGrpc.newBlockingStub(channels.createChannel("core-savings"));
        this.credentials = credentials;
        this.breaker = breakers.circuitBreaker("core-savings");
        this.deadline = deadline;
    }

    @Override
    public Outcome record(Movement movement) {
        CommandMetadata metadata = CommandMetadata.newBuilder()
                .setAccountId(accountOf(movement.memberId()))
                .setIdempotencyKey(movement.idempotencyKey().toString())
                .setActorRef(CallCredentialsHeaders.currentUser()
                        .map(Jwt::getSubject)
                        .orElse(SERVICE))
                .build();
        Money amount = Money.newBuilder()
                .setCurrencyCode("USD")
                .setMinorUnits(movement.amount().value())
                .build();
        return call(() -> movement.direction() == Direction.IN ? credit(metadata, amount) : debit(metadata, amount));
    }

    @Override
    public Outcome findByIdempotencyKey(UUID idempotencyKey) {
        GetMovementByIdempotencyKeyRequest request = GetMovementByIdempotencyKeyRequest.newBuilder()
                .setIdempotencyKey(idempotencyKey.toString())
                .build();
        return call(() -> {
            try {
                return outcomeOf(credentials
                        .prepare(stub, deadline)
                        .getMovementByIdempotencyKey(request)
                        .getMovement());
            } catch (StatusRuntimeException e) {
                if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                    return new Outcome.NotFound();
                }
                throw e;
            }
        });
    }

    /** MS-03 derives the account of a member this way. */
    private static String accountOf(MemberId member) {
        return UUID.nameUUIDFromBytes(("account:" + member.value()).getBytes(StandardCharsets.UTF_8))
                .toString();
    }

    private Outcome credit(CommandMetadata metadata, Money amount) {
        var request = CreditAccountRequest.newBuilder()
                .setMetadata(metadata)
                .setAmount(amount)
                .setDescriptionCode("TELLER_CREDIT")
                .build();
        return command(() -> outcomeOf(
                credentials.prepare(stub, deadline).creditAccount(request).getMovement()));
    }

    private Outcome debit(CommandMetadata metadata, Money amount) {
        var request = DebitAccountRequest.newBuilder()
                .setMetadata(metadata)
                .setAmount(amount)
                .setDescriptionCode("TELLER_DEBIT")
                .build();
        return command(() -> outcomeOf(
                credentials.prepare(stub, deadline).debitAccount(request).getMovement()));
    }

    /** A rejection is an answer, so it does not count against the circuit. */
    private static Outcome command(Supplier<Outcome> call) {
        try {
            return call.get();
        } catch (StatusRuntimeException e) {
            // Refused credentials, as when a job resends without a user: MS-03 is up
            if (e.getStatus().getCode() == Status.Code.UNAUTHENTICATED) {
                return new Outcome.NoAnswer();
            }
            return rejectionOf(e).orElseThrow(() -> e);
        }
    }

    private Outcome call(Supplier<Outcome> call) {
        try {
            return breaker.executeSupplier(call);
        } catch (CallNotPermittedException e) {
            LOG.warn("The circuit of MS-03 is open");
        } catch (RuntimeException e) {
            LOG.warn("MS-03 did not answer", e);
        }
        return new Outcome.NoAnswer();
    }

    private static Outcome outcomeOf(MovementResult movement) {
        if (movement.hasError()) {
            return rejected(movement.getError());
        }
        return movement.getMovementId().isEmpty()
                ? new Outcome.NoAnswer()
                : new Outcome.Recorded(UUID.fromString(movement.getMovementId()));
    }

    private static Optional<Outcome> rejectionOf(StatusRuntimeException failure) {
        if (!REJECTIONS.contains(failure.getStatus().getCode())) {
            return Optional.empty();
        }
        return StatusProto.fromThrowable(failure).getDetailsList().stream()
                .filter(detail -> detail.is(ErrorDetail.class))
                .findFirst()
                .map(detail -> rejected(unpack(detail)));
    }

    private static ErrorDetail unpack(Any detail) {
        try {
            return detail.unpack(ErrorDetail.class);
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalStateException("Unreadable error detail of MS-03", e);
        }
    }

    private static Outcome rejected(ErrorDetail error) {
        return new Outcome.Rejected(error.getCode().name().replaceFirst("^ERROR_CODE_", ""));
    }
}

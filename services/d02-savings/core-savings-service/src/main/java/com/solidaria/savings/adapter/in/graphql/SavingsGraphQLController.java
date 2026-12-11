package com.solidaria.savings.adapter.in.graphql;

import com.solidaria.savings.application.command.RebuildAccountUseCase;
import com.solidaria.savings.application.query.GetAccountStatementUseCase;
import com.solidaria.savings.application.query.GetClosingBalanceSnapshotsUseCase;
import com.solidaria.savings.application.query.GetMovementStatusUseCase;
import com.solidaria.savings.application.query.GetSettlementPositionUseCase;
import graphql.schema.DataFetchingEnvironment;
import java.time.Instant;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Mono;

@Controller
public class SavingsGraphQLController {

    private final GetAccountStatementUseCase statementUseCase;
    private final GetClosingBalanceSnapshotsUseCase snapshotUseCase;
    private final GetSettlementPositionUseCase settlementUseCase;
    private final GetMovementStatusUseCase movementStatusUseCase;
    private final RebuildAccountUseCase rebuildUseCase;

    public SavingsGraphQLController(
            GetAccountStatementUseCase statementUseCase,
            GetClosingBalanceSnapshotsUseCase snapshotUseCase,
            GetSettlementPositionUseCase settlementUseCase,
            GetMovementStatusUseCase movementStatusUseCase,
            RebuildAccountUseCase rebuildUseCase) {
        this.statementUseCase = statementUseCase;
        this.snapshotUseCase = snapshotUseCase;
        this.settlementUseCase = settlementUseCase;
        this.movementStatusUseCase = movementStatusUseCase;
        this.rebuildUseCase = rebuildUseCase;
    }

    @QueryMapping
    @Secured({"ACT-01", "ACT-02", "ACT-03", "ACT-04"})
    public Mono<Object> savingsAccount(@Argument String accountIdParam, DataFetchingEnvironment env) {
        authenticateAndCheckOwnership(accountIdParam, env);
        return Mono.fromCallable(() -> {
            return new Object() {
                public final String accountId = accountIdParam;
                public final String status = "ACTIVE";
            };
        });
    }

    @QueryMapping
    @Secured({"ACT-01", "ACT-02", "ACT-03", "ACT-04"})
    public Mono<Object> accountStatement(
            @Argument String accountId,
            @Argument String periodStart,
            @Argument String periodEnd,
            DataFetchingEnvironment env) {
        authenticateAndCheckOwnership(accountId, env);
        return Mono.fromCallable(() -> {
            var query = new GetAccountStatementUseCase.GetAccountStatementQuery(
                    accountId, Instant.parse(periodStart), Instant.parse(periodEnd), 0, 10);
            return statementUseCase.execute(query);
        });
    }

    @MutationMapping
    @Secured("ACT-04")
    public Mono<Object> rebuildAccountProjection(
            @Argument String accountId,
            @Argument String idempotencyKey,
            @Argument String requestedAt,
            DataFetchingEnvironment env) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null
                || !auth.getAuthorities().stream()
                        .anyMatch(a -> a.getAuthority().equals("ACT-04"))) {
            throw new AccessDeniedException("ACT-04 required for rebuildAccountProjection");
        }
        return Mono.fromCallable(() -> {
            var command = new RebuildAccountUseCase.RebuildAccountCommand(accountId);
            return rebuildUseCase.execute(command);
        });
    }

    @SchemaMapping(typeName = "Query", field = "movementStatus")
    public Mono<Object> movementStatus(@Argument String idempotencyKey) {
        return Mono.fromCallable(() -> {
            var query = new GetMovementStatusUseCase.GetMovementStatusQuery(idempotencyKey);
            return movementStatusUseCase.execute(query);
        });
    }

    @SchemaMapping(typeName = "Query", field = "settlementPosition")
    public Mono<Object> settlementPosition(
            @Argument String accountId, @Argument String asOf, DataFetchingEnvironment env) {
        authenticateAndCheckOwnership(accountId, env);
        return Mono.fromCallable(() -> {
            var query = new GetSettlementPositionUseCase.GetSettlementPositionQuery(accountId, Instant.parse(asOf));
            return settlementUseCase.execute(query);
        });
    }

    @SchemaMapping(typeName = "Query", field = "closingBalanceSnapshots")
    public Mono<Object> closingBalanceSnapshots(
            @Argument String accountId, @Argument String from, @Argument String to, DataFetchingEnvironment env) {
        authenticateAndCheckOwnership(accountId, env);
        return Mono.fromCallable(() -> {
            var query = new GetClosingBalanceSnapshotsUseCase.GetClosingBalanceSnapshotsQuery(
                    accountId, Instant.parse(from), Instant.parse(to));
            return snapshotUseCase.execute(query);
        });
    }

    private void authenticateAndCheckOwnership(String accountId, DataFetchingEnvironment env) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw new AccessDeniedException("Authentication required");
        }

        String subject = jwt.getSubject();
        String midClaim = jwt.getClaimAsString("mid");

        boolean isAct01 =
                auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ACT-01"));
        if (isAct01) {
            if (subject == null || !subject.equals(accountId) && (midClaim == null || !midClaim.equals(accountId))) {
                throw new AccessDeniedException("ACT-01: Member " + subject + " cannot access account " + accountId);
            }
        }
    }
}

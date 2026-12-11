package com.solidaria.savings.adapter.in.graphql;

import com.solidaria.savings.application.port.in.AccountCommandUseCase;
import com.solidaria.savings.application.port.in.AccountQueryUseCase;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Mono;

@Controller
public class SavingsGraphQLController {

    private final AccountQueryUseCase queryUseCase;
    private final AccountCommandUseCase commandUseCase;

    public SavingsGraphQLController(AccountQueryUseCase queryUseCase, AccountCommandUseCase commandUseCase) {
        this.queryUseCase = queryUseCase;
        this.commandUseCase = commandUseCase;
    }

    @QueryMapping
    public Mono<Object> savingsAccount(String accountId) {
        return Mono.fromCallable(() -> queryUseCase.getAccount(accountId));
    }

    @QueryMapping
    public Mono<Object> accountStatement(String accountId, String periodStart, String periodEnd) {
        return Mono.empty();
    }

    @MutationMapping
    public Mono<Object> rebuildAccountProjection(String accountId, String idempotencyKey, String requestedAt) {
        return Mono.empty();
    }
}

package com.solidariaplus.tellertreasury.tellertransactions.adapter.in.scheduler;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.InboundAdapter;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResolveUncertainUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Settles the operations that MS-03 did not answer (RF-08-05). */
@Component
@InboundAdapter
public class ResolverScheduler {

    private final ResolveUncertainUseCase resolver;

    public ResolverScheduler(ResolveUncertainUseCase resolver) {
        this.resolver = resolver;
    }

    @Scheduled(fixedDelayString = "${solidaria.teller.resolver.interval-ms:10000}")
    void resolve() {
        resolver.resolve();
    }
}

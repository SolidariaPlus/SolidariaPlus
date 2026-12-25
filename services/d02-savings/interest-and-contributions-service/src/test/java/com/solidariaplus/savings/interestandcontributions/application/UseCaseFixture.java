package com.solidariaplus.savings.interestandcontributions.application;

import com.solidariaplus.savings.interestandcontributions.application.command.ArrearsUpdater;
import com.solidariaplus.savings.interestandcontributions.application.command.DueIssuer;
import com.solidariaplus.savings.interestandcontributions.application.command.RunExecutor;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.interest.DayCountBasis;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/** Shared wiring of the use case tests; pages of two force pagination. */
public abstract class UseCaseFixture {

    protected static final Instant NOW = Instant.parse("2027-02-10T15:00:00Z");

    protected final InMemoryPorts ports = new InMemoryPorts();
    protected final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    protected final ContributionsSettings settings = new ContributionsSettings(
            "SAVINGS", DayCountBasis.FIXED_365, new BigDecimal("0.10"), MoneyCents.of(2_000), 15, 5, 2);
    protected final RunExecutor runs =
            new RunExecutor(ports.runPort, ports.transactions, ports.monitor, ports.audit, clock);
    protected final DueIssuer issuer =
            new DueIssuer(runs, ports.memberPort, ports.duePort, ports.transactions, settings);
    protected final ArrearsUpdater arrears =
            new ArrearsUpdater(ports.duePort, ports.arrearsPort, ports.outbox, settings, clock);
}

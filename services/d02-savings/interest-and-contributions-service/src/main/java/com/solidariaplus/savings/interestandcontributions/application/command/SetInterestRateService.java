package com.solidariaplus.savings.interestandcontributions.application.command;

import com.solidariaplus.savings.interestandcontributions.application.ContributionsSettings;
import com.solidariaplus.savings.interestandcontributions.application.port.in.SetInterestRateUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.AuditPort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestRatePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRatePolicy;
import java.time.Clock;

/** Sets a rate under the legal maximum (RF-04-05, RN-02-08). */
public class SetInterestRateService implements SetInterestRateUseCase {

    private final InterestRatePort rates;
    private final TransactionPort transactions;
    private final ContributionsSettings settings;
    private final Auditor auditor;
    private final Clock clock;

    public SetInterestRateService(
            InterestRatePort rates,
            TransactionPort transactions,
            ContributionsSettings settings,
            AuditPort audit,
            Clock clock) {
        this.rates = rates;
        this.transactions = transactions;
        this.settings = settings;
        this.auditor = new Auditor(audit, clock);
        this.clock = clock;
    }

    @Override
    public InterestRate set(Command command) {
        InterestRate rate =
                new InterestRate(command.productCode(), command.annualRate(), command.effectiveFrom(), clock.instant());
        new InterestRatePolicy(settings.legalMaximumRate()).requireAllowed(rate);
        transactions.run(() -> {
            rates.save(rate);
            auditor.board("SET_INTEREST_RATE", command.actor(), "INTEREST_RATE", rate.version(), null);
        });
        return rate;
    }
}

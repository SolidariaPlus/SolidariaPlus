package com.solidariaplus.savings.interestandcontributions.application.query;

import com.solidariaplus.savings.interestandcontributions.application.port.in.ListInterestRatesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.InterestRatePort;
import com.solidariaplus.savings.interestandcontributions.application.port.output.TransactionPort;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import java.util.List;

public class ListInterestRatesService implements ListInterestRatesUseCase {

    private final InterestRatePort rates;
    private final TransactionPort transactions;

    public ListInterestRatesService(InterestRatePort rates, TransactionPort transactions) {
        this.rates = rates;
        this.transactions = transactions;
    }

    @Override
    public List<InterestRate> list(String productCode) {
        return transactions.inTransaction(
                () -> productCode == null ? rates.findAll() : rates.findByProduct(productCode));
    }
}

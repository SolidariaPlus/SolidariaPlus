package com.solidaria.savings.application.port.output;

import com.solidaria.savings.domain.Hold;
import java.util.Optional;

public interface HoldRepository {

    Optional<Hold> findById(String holdId);

    void save(Hold hold);

    /** Active collateral hold of a loan: its hold id is the loan reference (RN-03-19). */
    Optional<Hold> findActiveCollateralByLoan(String loanRef);

    void delete(String holdId);
}

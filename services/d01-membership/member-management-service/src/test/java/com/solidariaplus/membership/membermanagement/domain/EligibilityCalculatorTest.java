package com.solidariaplus.membership.membermanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.service.EligibilityCalculator;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EligibilityCalculatorTest {

    @ParameterizedTest
    @CsvSource({
        "CONTRIBUTION_ARREARS, false, false, true",
        "CREDIT_DELINQUENCY, true, false, true",
        "SETTLEMENT_IN_PROGRESS, false, false, true"
    })
    void limitsRightsByReportedRestriction(Restriction restriction, boolean transact, boolean credit, boolean vote) {
        Eligibility eligibility =
                EligibilityCalculator.derive(MemberStatus.ACTIVE, Set.of(restriction), 3, Instant.EPOCH);

        assertThat(eligibility.canTransact()).isEqualTo(transact);
        assertThat(eligibility.canApplyForCredit()).isEqualTo(credit);
        assertThat(eligibility.canVote()).isEqualTo(vote);
    }

    @Test
    void replacesTheStatusRestriction() {
        Eligibility eligibility =
                EligibilityCalculator.derive(MemberStatus.SUSPENDED, Set.of(Restriction.PENDING), 2, Instant.EPOCH);

        assertThat(eligibility.restrictions()).containsExactly(Restriction.SUSPENDED);
        assertThat(eligibility.canVote()).isFalse();
    }
}

package com.solidariaplus.membership.membermanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.domain.model.Eligibility;
import com.solidariaplus.membership.membermanagement.domain.model.MemberStatus;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.service.EligibilityCalculator;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Every combination of member status and reported facts (RN-01-06 to RN-01-08, RF-01-09). */
class EligibilityCalculatorTest {

    @ParameterizedTest(name = "arrears={0} delinquency={1} settlement={2}")
    @CsvSource({
        "false, false, false, true, true, true",
        "true, false, false, true, false, false",
        "false, true, false, true, false, true",
        "false, false, true, false, false, true",
        "true, true, false, true, false, false",
        "true, false, true, false, false, false",
        "false, true, true, false, false, true",
        "true, true, true, false, false, false"
    })
    void decidesTheRightsOfAnActiveMember(
            boolean arrears, boolean delinquency, boolean settlement, boolean transact, boolean credit, boolean vote) {
        Set<Restriction> facts = EnumSet.noneOf(Restriction.class);
        if (arrears) {
            facts.add(Restriction.CONTRIBUTION_ARREARS);
        }
        if (delinquency) {
            facts.add(Restriction.CREDIT_DELINQUENCY);
        }
        if (settlement) {
            facts.add(Restriction.SETTLEMENT_IN_PROGRESS);
        }

        Eligibility eligibility = EligibilityCalculator.derive(MemberStatus.ACTIVE, facts, 3, Instant.EPOCH);

        assertThat(eligibility.canTransact()).isEqualTo(transact);
        assertThat(eligibility.canApplyForCredit()).isEqualTo(credit);
        assertThat(eligibility.canVote()).isEqualTo(vote);
        assertThat(eligibility.restrictions()).containsExactlyElementsOf(facts);
    }

    @ParameterizedTest
    @EnumSource(value = MemberStatus.class, names = "ACTIVE", mode = EnumSource.Mode.EXCLUDE)
    void givesNoRightsToAMemberWhoIsNotActive(MemberStatus status) {
        for (Set<Restriction> facts : Set.of(
                EnumSet.noneOf(Restriction.class),
                EnumSet.of(Restriction.CONTRIBUTION_ARREARS, Restriction.CREDIT_DELINQUENCY))) {
            Eligibility eligibility = EligibilityCalculator.derive(status, facts, 2, Instant.EPOCH);

            assertThat(eligibility.canTransact()).isFalse();
            assertThat(eligibility.canApplyForCredit()).isFalse();
            assertThat(eligibility.canVote()).isFalse();
            assertThat(eligibility.restrictions())
                    .contains(Restriction.valueOf(status.name()))
                    .containsAll(facts);
        }
    }

    @Test
    void replacesTheStatusRestriction() {
        Eligibility eligibility =
                EligibilityCalculator.derive(MemberStatus.SUSPENDED, Set.of(Restriction.PENDING), 2, Instant.EPOCH);

        assertThat(eligibility.restrictions()).containsExactly(Restriction.SUSPENDED);
    }
}

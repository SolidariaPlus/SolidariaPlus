package com.solidariaplus.membership.membermanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.domain.model.MatchType;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedEntry;
import com.solidariaplus.membership.membermanagement.domain.service.NameSimilarity;
import com.solidariaplus.membership.membermanagement.domain.service.ScreeningPolicy;
import org.junit.jupiter.api.Test;

class ScreeningPolicyTest {
    private static final double THRESHOLD = 0.92;

    @Test
    void matchesByIdentityNumberWhateverTheName() {
        var hit = ScreeningPolicy.match(
                new RestrictedEntry("R-1", "1710034065", "Somebody Else"), "1710034065", "Ana Mora", THRESHOLD);

        assertThat(hit).hasValueSatisfying(match -> {
            assertThat(match.matchType()).isEqualTo(MatchType.IDENTITY_NUMBER);
            assertThat(match.score()).isEqualTo(1.0);
        });
    }

    @Test
    void ignoresAccentsCaseAndWordOrder() {
        assertThat(NameSimilarity.of("PEREZ ANDRADE, José", "jose pérez andrade"))
                .isEqualTo(1.0);
    }

    @Test
    void matchesASimilarNameAboveTheThreshold() {
        var hit = ScreeningPolicy.match(
                new RestrictedEntry("R-2", null, "Jonathan Villavicencio"),
                "1710034065",
                "Jonathan Villavicensio",
                THRESHOLD);

        assertThat(hit).hasValueSatisfying(match -> {
            assertThat(match.matchType()).isEqualTo(MatchType.NAME_SIMILARITY);
            assertThat(match.score()).isBetween(THRESHOLD, 1.0);
        });
    }

    @Test
    void doesNotMatchADifferentPerson() {
        assertThat(ScreeningPolicy.match(
                        new RestrictedEntry("R-3", "0102030400", "Carlos Zambrano"),
                        "1710034065",
                        "Ana Mora",
                        THRESHOLD))
                .isEmpty();
        assertThat(NameSimilarity.of("", "Ana")).isZero();
    }
}

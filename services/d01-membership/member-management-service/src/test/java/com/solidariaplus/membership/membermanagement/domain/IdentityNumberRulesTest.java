package com.solidariaplus.membership.membermanagement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.domain.service.IdentityNumberRules;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** RN-01-02 and the acceptance examples of RF-01-02. */
class IdentityNumberRulesTest {

    @ParameterizedTest
    @ValueSource(strings = {"1710034065", "0102030400", "3050000003"})
    void acceptsAValidCheckDigit(String identityNumber) {
        assertThat(IdentityNumberRules.isValid(identityNumber)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "1234567890", // wrong check digit (RF-01-02)
                "1710034064", // wrong check digit
                "0010034065", // province 00
                "2510034065", // province 25
                "1760034065", // third digit 6
                "171003406", // nine digits
                "17100340650", // eleven digits
                "17100340AB"
            })
    void rejectsEverythingElse(String identityNumber) {
        assertThat(IdentityNumberRules.isValid(identityNumber)).isFalse();
    }
}

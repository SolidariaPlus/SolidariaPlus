package com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal;

import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.MEMBER;
import static com.solidariaplus.tellertreasury.tellertransactions.domain.Fixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import java.security.SecureRandom;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class WithdrawalTest {

    private final LockoutPolicy policy = new LockoutPolicy(3, Duration.ofMinutes(15));
    private final byte[] right = {1, 2, 3};
    private final byte[] wrong = {9};
    private final CodeChallenge challenge = CodeChallenge.issue(right, NOW);

    @Test
    void verifiesTheRightCodeAndConsumesIt() {
        CodeAttempt attempt = challenge.attempt(right, NOW.plusSeconds(10), policy);

        assertThat(attempt.outcome()).isEqualTo(CodeAttempt.Outcome.VERIFIED);
        assertThat(attempt.remaining()).isEmpty();
    }

    @Test
    void locksOnTheThirdFailure() {
        CodeAttempt first = challenge.attempt(wrong, NOW, policy);
        CodeAttempt second = first.remaining().orElseThrow().attempt(wrong, NOW, policy);
        CodeAttempt third = second.remaining().orElseThrow().attempt(wrong, NOW, policy);

        assertThat(first.outcome()).isEqualTo(CodeAttempt.Outcome.REJECTED);
        assertThat(second.remaining().orElseThrow().failedAttempts()).isEqualTo(2);
        assertThat(third.outcome()).isEqualTo(CodeAttempt.Outcome.LOCKED);
        assertThat(third.remaining()).isEmpty();
        assertThat(third.lockedUntil()).contains(NOW.plus(Duration.ofMinutes(15)));
    }

    @Test
    void expiresAfter120Seconds() {
        CodeAttempt attempt = challenge.attempt(right, NOW.plusSeconds(120), policy);

        assertThat(attempt.outcome()).isEqualTo(CodeAttempt.Outcome.EXPIRED);
        assertThat(attempt.remaining()).isEmpty();
    }

    @Test
    void generatesSixDigitCodes() {
        assertThat(WithdrawalCode.generate(new SecureRandom()).value()).matches("[0-9]{6}");
        assertThatThrownBy(() -> new WithdrawalCode("12a456")).isInstanceOf(DomainException.class);
        assertThat(new WithdrawalCode("123456").signedContent(MEMBER)).isNotEmpty();
        assertThat(new WithdrawalCode("123456")).hasToString("WithdrawalCode[******]");
    }

    @Test
    void takesExactlyOneKindOfAuthorization() {
        assertThat(WithdrawalAuthorization.of("123456", null)).isInstanceOf(WithdrawalAuthorization.Code.class);
        assertThat(WithdrawalAuthorization.of(null, "Signed at the window"))
                .isInstanceOf(WithdrawalAuthorization.Attestation.class);
        assertThatThrownBy(() -> WithdrawalAuthorization.of(null, " ")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> WithdrawalAuthorization.of("123456", "both")).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsAPolicyWithoutAttempts() {
        assertThatThrownBy(() -> new LockoutPolicy(0, Duration.ofMinutes(1))).isInstanceOf(DomainException.class);
    }
}

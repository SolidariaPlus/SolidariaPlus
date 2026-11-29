package com.solidariaplus.membership.membermanagement.domain.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DomainErrorTest {

    @Test
    void memberNotFoundExceptionShouldHaveCorrectCode() {
        MemberNotFoundException ex = new MemberNotFoundException("member-123");
        assertThat(ex.getErrorCode()).isEqualTo("MEMBER_NOT_FOUND");
        assertThat(ex.getMessage()).contains("member-123");
    }

    @Test
    void memberNotEligibleExceptionShouldHaveCorrectCode() {
        MemberNotEligibleException ex = new MemberNotEligibleException("member-123");
        assertThat(ex.getErrorCode()).isEqualTo("MEMBER_NOT_ELIGIBLE");
        assertThat(ex.getMessage()).contains("member-123");
    }

    @Test
    void identityNumberInvalidExceptionShouldHaveCorrectCode() {
        IdentityNumberInvalidException ex = new IdentityNumberInvalidException("1234567890");
        assertThat(ex.getErrorCode()).isEqualTo("IDENTITY_NUMBER_INVALID");
        assertThat(ex.getMessage()).contains("1234567890");
    }

    @Test
    void identityNumberAlreadyRegisteredExceptionShouldHaveCorrectCode() {
        IdentityNumberAlreadyRegisteredException ex = new IdentityNumberAlreadyRegisteredException("1234567890");
        assertThat(ex.getErrorCode()).isEqualTo("IDENTITY_NUMBER_ALREADY_REGISTERED");
        assertThat(ex.getMessage()).contains("1234567890");
    }

    @Test
    void bondTypeNotAcceptedExceptionShouldHaveCorrectCode() {
        BondTypeNotAcceptedException ex = new BondTypeNotAcceptedException("INVALID_TYPE");
        assertThat(ex.getErrorCode()).isEqualTo("BOND_TYPE_NOT_ACCEPTED");
        assertThat(ex.getMessage()).contains("INVALID_TYPE");
    }

    @Test
    void bondNotCertifiedExceptionShouldHaveCorrectCode() {
        BondNotCertifiedException ex = new BondNotCertifiedException("member-123");
        assertThat(ex.getErrorCode()).isEqualTo("BOND_NOT_CERTIFIED");
        assertThat(ex.getMessage()).contains("member-123");
    }

    @Test
    void assemblyMinutesRequiredExceptionShouldHaveCorrectCode() {
        AssemblyMinutesRequiredException ex = new AssemblyMinutesRequiredException();
        assertThat(ex.getErrorCode()).isEqualTo("ASSEMBLY_MINUTES_REQUIRED");
    }

    @Test
    void settlementObligationsExceedPositionExceptionShouldHaveCorrectCode() {
        SettlementObligationsExceedPositionException ex = new SettlementObligationsExceedPositionException();
        assertThat(ex.getErrorCode()).isEqualTo("SETTLEMENT_OBLIGATIONS_EXCEED_POSITION");
    }

    @Test
    void kycFileNotReadyExceptionShouldHaveCorrectCode() {
        KycFileNotReadyException ex = new KycFileNotReadyException("member-123");
        assertThat(ex.getErrorCode()).isEqualTo("KYC_FILE_NOT_READY");
        assertThat(ex.getMessage()).contains("member-123");
    }

    @Test
    void eligibilityReplicaStaleExceptionShouldHaveCorrectCode() {
        EligibilityReplicaStaleException ex = new EligibilityReplicaStaleException("member-123");
        assertThat(ex.getErrorCode()).isEqualTo("ELIGIBILITY_REPLICA_STALE");
        assertThat(ex.getMessage()).contains("member-123");
    }

    @Test
    void invalidStateTransitionExceptionShouldHaveCorrectCode() {
        InvalidStateTransitionException ex = new InvalidStateTransitionException("PENDING", "SUSPENDED", "suspend");
        assertThat(ex.getErrorCode()).isEqualTo("INVALID_STATE_TRANSITION");
        assertThat(ex.getMessage()).contains("PENDING");
        assertThat(ex.getMessage()).contains("SUSPENDED");
        assertThat(ex.getMessage()).contains("suspend");
    }

    @Test
    void validationExceptionShouldHaveCorrectCode() {
        ValidationException ex = new ValidationException("Invalid input");
        assertThat(ex.getErrorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(ex.getMessage()).isEqualTo("Invalid input");
    }

    @Test
    void concurrentModificationExceptionShouldHaveCorrectCode() {
        ConcurrentModificationException ex = new ConcurrentModificationException("Member");
        assertThat(ex.getErrorCode()).isEqualTo("CONCURRENT_MODIFICATION");
        assertThat(ex.getMessage()).contains("Member");
    }

    @Test
    void idempotencyKeyReusedExceptionShouldHaveCorrectCode() {
        IdempotencyKeyReusedException ex = new IdempotencyKeyReusedException("key-123");
        assertThat(ex.getErrorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(ex.getMessage()).contains("key-123");
    }
}

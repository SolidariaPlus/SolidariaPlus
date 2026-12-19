package com.solidaria.savings.adapter.in.kafka;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.solidaria.savings.application.command.OpenSavingsAccountUseCase;
import com.solidaria.savings.application.command.ReleaseHoldUseCase;
import com.solidaria.savings.application.command.RevokeSessionUseCase;
import com.solidaria.savings.application.command.SyncEligibilityReplicaUseCase;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class KafkaConsumersTest {

    private static final Instant AT = Instant.parse("2026-12-11T10:00:00Z");

    private final JsonMapper mapper = JsonMapper.builder().build();
    private OpenSavingsAccountUseCase open;
    private SyncEligibilityReplicaUseCase eligibility;
    private ReleaseHoldUseCase release;
    private RevokeSessionUseCase revoke;
    private MemberEventsKafkaConsumer members;
    private LoanEventsKafkaConsumer loans;
    private SessionRevokedKafkaConsumer sessions;

    @BeforeEach
    void setUp() {
        open = mock(OpenSavingsAccountUseCase.class);
        eligibility = mock(SyncEligibilityReplicaUseCase.class);
        release = mock(ReleaseHoldUseCase.class);
        revoke = mock(RevokeSessionUseCase.class);
        members = new MemberEventsKafkaConsumer(open, eligibility, mapper);
        loans = new LoanEventsKafkaConsumer(release, mapper);
        sessions = new SessionRevokedKafkaConsumer(revoke, mapper);
    }

    private static String event(String type, String data) {
        return "{\"specversion\":\"1.0\",\"id\":\"evt-1\",\"type\":\"" + type + "\",\"data\":" + data + "}";
    }

    @Test
    void anAdmissionOpensTheAccountAndMakesTheMemberEligible() {
        members.consume(event(
                MemberEventsKafkaConsumer.MEMBER_ADMITTED,
                "{\"memberId\":\"m-1\",\"memberNumber\":\"42\",\"admittedAt\":\"2026-12-11T10:00:00Z\"}"));

        verify(open).execute(new OpenSavingsAccountUseCase.OpenAccountCommand("evt-1", "m-1", "USD", AT));
        verify(eligibility).memberAdmitted("m-1", AT);
    }

    @Test
    void anEligibilityChangeCarriesTheDecisionOfMs01() {
        String data = "{\"memberId\":\"m-1\",\"version\":3,\"canTransact\":%s,\"canApplyForCredit\":false,"
                + "\"canVote\":false,\"restrictions\":[\"SUSPENDED\"],\"effectiveAt\":\"2026-12-11T10:00:00Z\"}";

        members.consume(event(MemberEventsKafkaConsumer.ELIGIBILITY_CHANGED, data.formatted("false")));
        members.consume(event(MemberEventsKafkaConsumer.ELIGIBILITY_CHANGED, data.formatted("true")));

        verify(eligibility).eligibilityChanged("m-1", 3, false, AT);
        verify(eligibility).eligibilityChanged("m-1", 3, true, AT);
    }

    @Test
    void anEligibilityChangeWithoutTheFlagIsNotRetryable() {
        assertThatThrownBy(() -> members.consume(event(
                        MemberEventsKafkaConsumer.ELIGIBILITY_CHANGED,
                        "{\"memberId\":\"m-1\",\"version\":3,\"effectiveAt\":\"2026-12-11T10:00:00Z\"}")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aHeartbeatRefreshesTheReplicaWithItsWatermark() {
        members.consume(event(
                MemberEventsKafkaConsumer.ELIGIBILITY_HEARTBEAT,
                "{\"watermark\":\"2026-12-11T09:59:00Z\",\"emittedAt\":\"2026-12-11T10:00:00Z\"}"));

        verify(eligibility).heartbeat(Instant.parse("2026-12-11T09:59:00Z"), AT);
    }

    @Test
    void aHeartbeatWithoutWatermarkUsesItsEmissionTime() {
        members.consume(
                event(MemberEventsKafkaConsumer.ELIGIBILITY_HEARTBEAT, "{\"emittedAt\":\"2026-12-11T10:00:00Z\"}"));

        verify(eligibility).heartbeat(AT, AT);
    }

    @Test
    void theKebabCaseTypeOfTheOldContractIsStillUnderstood() {
        members.consume(event(
                "com.solidaria.membership.eligibility-changed.v1",
                "{\"memberRef\":\"m-1\",\"version\":3,\"canTransact\":true,\"changedAt\":\"2026-12-11T10:00:00Z\"}"));

        verify(eligibility).eligibilityChanged("m-1", 3, true, AT);
    }

    @Test
    void anUnknownTypeIsIgnored() {
        members.consume(event("com.solidaria.membership.something-else.v1", "{}"));

        verify(open, never()).execute(any());
        verify(eligibility, never()).sync(any());
    }

    @Test
    void aMalformedMessageIsNotRetryable() {
        assertThatThrownBy(() -> members.consume("not json")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> members.consume(event(MemberEventsKafkaConsumer.MEMBER_ADMITTED, "{}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> members.consume("{\"id\":\"x\"}")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aClosedLoanReleasesItsCollateral() {
        loans.consume(event(
                LoanEventsKafkaConsumer.LOAN_CLOSED,
                "{\"loanId\":\"loan-1\",\"memberId\":\"m-1\",\"closedAt\":\"2026-12-11T10:00:00Z\"}"));

        verify(release).releaseCollateralOfClosedLoan(new ReleaseHoldUseCase.LoanClosedCommand("loan-1", "m-1", AT));
    }

    @Test
    void otherLoanEventsAreIgnored() {
        loans.consume(event("ec.solidariaplus.loans.LoanApproved.v1", "{}"));

        verify(release, never()).releaseCollateralOfClosedLoan(any());
    }

    @Test
    void aRevokedSessionIsRememberedWithItsRevocationTime() {
        sessions.consume(event(
                SessionRevokedKafkaConsumer.SESSION_REVOKED,
                "{\"subject\":\"user-1\",\"sessionId\":\"sid-1\",\"scope\":\"SESSION\",\"reason\":\"SIGN_OUT\","
                        + "\"revokedAt\":\"2026-12-11T10:00:00Z\",\"tokensExpireBy\":\"2026-12-11T10:10:00Z\"}"));

        verify(revoke).execute(new RevokeSessionUseCase.RevokeSessionCommand("sid-1", AT));
    }

    @Test
    void revokingAllSessionsOfASubjectRevokesBySubject() {
        sessions.consume(event(
                SessionRevokedKafkaConsumer.SESSION_REVOKED,
                "{\"subject\":\"user-1\",\"scope\":\"ALL_SESSIONS\",\"reason\":\"MEMBERSHIP_ENDED\","
                        + "\"revokedAt\":\"2026-12-11T10:00:00Z\",\"tokensExpireBy\":\"2026-12-11T10:10:00Z\"}"));

        verify(revoke).execute(RevokeSessionUseCase.RevokeSessionCommand.allSessionsOf("user-1", AT));
    }

    @Test
    void otherIdentityEventsAreIgnored() {
        sessions.consume(event("ec.solidariaplus.compliance.AuditRecord.v1", "{}"));

        verify(revoke, never()).execute(any());
    }
}

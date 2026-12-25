package com.solidariaplus.savings.interestandcontributions.adapter.in.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.solidariaplus.savings.interestandcontributions.application.port.in.ReceivePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReplicateMemberUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReversePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class KafkaConsumersTest {

    private static final UUID ID = new UUID(0, 1);
    private static final String TIME = "2027-01-15T12:00:00Z";

    private final JsonMapper mapper = JsonMapper.builder().build();
    private final ReceivePaymentUseCase receive = mock(ReceivePaymentUseCase.class);
    private final ReversePaymentUseCase reverse = mock(ReversePaymentUseCase.class);
    private final ReplicateMemberUseCase replicate = mock(ReplicateMemberUseCase.class);
    private final RevokeSessionUseCase revoke = mock(RevokeSessionUseCase.class);
    private final TellerEventsKafkaConsumer teller = new TellerEventsKafkaConsumer(receive, reverse, mapper);
    private final MemberEventsKafkaConsumer members = new MemberEventsKafkaConsumer(replicate, mapper);
    private final SessionRevokedKafkaConsumer sessions = new SessionRevokedKafkaConsumer(revoke, mapper);

    private static String event(String type, String data) {
        return """
                {"specversion":"1.0","id":"evt-1","source":"test","type":"%s","time":"%s","data":{%s}}
                """.formatted(type, TIME, data);
    }

    private static String payment(long cents) {
        return event(
                TellerEventsKafkaConsumer.RECEIVED,
                ("\"paymentId\":\"%s\",\"transactionId\":\"%s\",\"memberId\":\"%s\","
                                + "\"amountCents\":%d,\"occurredAt\":\"%s\"")
                        .formatted(ID, ID, ID, cents, TIME));
    }

    @Test
    void passesPaymentsAndReversalsToTheUseCases() {
        teller.consume(payment(500));
        teller.consume(event(
                TellerEventsKafkaConsumer.REVERSED,
                "\"reversalId\":\"%s\",\"paymentId\":\"%s\",\"transactionId\":\"%s\",\"occurredAt\":\"%s\""
                        .formatted(ID, ID, ID, TIME)));

        verify(receive)
                .receive(new ReceivePaymentUseCase.Command(
                        "evt-1", ID, ID, ID, MoneyCents.of(500), Instant.parse(TIME)));
        verify(reverse).reverse(new ReversePaymentUseCase.Command("evt-1", ID, ID, ID, Instant.parse(TIME)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "not json",
                "[]",
                "{\"id\":\"1\"}",
                "{\"specversion\":\"1.0\",\"id\":\"1\",\"source\":\"s\",\"type\":\"t\"}",
                "{\"specversion\":\"1.0\",\"source\":\"s\",\"type\":\"t\",\"data\":{}}"
            })
    void anInvalidCloudEventCanNeverSucceed(String message) {
        assertThatThrownBy(() -> teller.consume(message)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(receive, reverse);
    }

    @Test
    void onlyAnUnknownMemberIsRetried() {
        assertThatThrownBy(() -> teller.consume(payment(0))).isInstanceOf(IllegalArgumentException.class);

        doThrow(new DomainException(DomainException.Code.MEMBER_NOT_FOUND, "x"))
                .when(receive)
                .receive(any());
        assertThatThrownBy(() -> teller.consume(payment(1))).isInstanceOf(DomainException.class);

        doThrow(new DomainException(DomainException.Code.VALIDATION_FAILED, "x"))
                .when(receive)
                .receive(any());
        assertThatThrownBy(() -> teller.consume(payment(1))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void replicatesAdmissionsSuspensionsAndExits() {
        String data = "\"memberId\":\"" + ID + "\"";

        members.consume(event(MemberEventsKafkaConsumer.ADMITTED, data));
        members.consume(event(MemberEventsKafkaConsumer.ENDED, data));
        members.consume(event("ec.solidariaplus.membership.EligibilityChanged.v1", data));

        verify(replicate).replicate("evt-1", ID, true, Instant.parse(TIME));
        verify(replicate).replicate("evt-1", ID, false, Instant.parse(TIME));
        assertThat(org.mockito.Mockito.mockingDetails(replicate).getInvocations())
                .hasSize(2);
    }

    @Test
    void revokesOneSessionOrAllOfThem() {
        String at = "\"revokedAt\":\"" + TIME + "\"";

        sessions.consume(event(
                SessionRevokedKafkaConsumer.SESSION_REVOKED,
                "\"scope\":\"SESSION\",\"sessionId\":\"sid-1\",\"subject\":\"sub\"," + at));
        sessions.consume(event(
                SessionRevokedKafkaConsumer.SESSION_REVOKED, "\"scope\":\"ALL_SESSIONS\",\"subject\":\"sub\"," + at));
        sessions.consume(event("ec.solidariaplus.identity.UserCreated.v1", at));

        verify(revoke).revoke(new RevokeSessionUseCase.Command("sid-1", null, Instant.parse(TIME)));
        verify(revoke).revoke(new RevokeSessionUseCase.Command(null, "sub", Instant.parse(TIME)));
        assertThat(org.mockito.Mockito.mockingDetails(revoke).getInvocations()).hasSize(2);
    }
}

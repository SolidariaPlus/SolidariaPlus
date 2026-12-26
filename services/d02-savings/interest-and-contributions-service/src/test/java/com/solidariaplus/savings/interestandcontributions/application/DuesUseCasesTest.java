package com.solidariaplus.savings.interestandcontributions.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.solidariaplus.savings.interestandcontributions.application.command.ArrearsEvaluationService;
import com.solidariaplus.savings.interestandcontributions.application.command.ExtraordinaryDueService;
import com.solidariaplus.savings.interestandcontributions.application.command.OrdinaryDuesService;
import com.solidariaplus.savings.interestandcontributions.application.command.ReceivePaymentService;
import com.solidariaplus.savings.interestandcontributions.application.command.ReplicateMemberService;
import com.solidariaplus.savings.interestandcontributions.application.command.ReversePaymentService;
import com.solidariaplus.savings.interestandcontributions.application.command.RevokeSessionService;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueExtraordinaryDueUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReceivePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReversePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import com.solidariaplus.savings.interestandcontributions.application.query.MemberDuesService;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.dues.MinutesReference;
import com.solidariaplus.savings.interestandcontributions.domain.event.DomainEvent;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class DuesUseCasesTest extends UseCaseFixture {

    private static final UUID MEMBER = new UUID(0, 1);

    private final OrdinaryDuesService ordinary = new OrdinaryDuesService(runs, issuer, settings);
    private final ReceivePaymentService receive = new ReceivePaymentService(
            ports.processedEvents,
            ports.memberPort,
            ports.duePort,
            ports.paymentPort,
            arrears,
            ports.transactions,
            ports.audit,
            clock);
    private final ReversePaymentService reverse = new ReversePaymentService(
            ports.processedEvents,
            ports.duePort,
            ports.paymentPort,
            arrears,
            ports.outbox,
            ports.transactions,
            ports.audit,
            clock);
    private final ArrearsEvaluationService sweep =
            new ArrearsEvaluationService(ports.duePort, arrears, ports.transactions, settings);
    private final MemberDuesService memberDues =
            new MemberDuesService(ports.memberPort, ports.duePort, ports.arrearsPort, ports.transactions);

    @BeforeEach
    void threeActiveMembersAndOneFormer() {
        ReplicateMemberService replicate =
                new ReplicateMemberService(ports.processedEvents, ports.memberPort, ports.transactions);
        for (int i = 1; i <= 4; i++) {
            replicate.replicate("member-" + i, new UUID(0, i), i < 4, NOW);
        }
        replicate.replicate("member-1", MEMBER, false, NOW);
    }

    private static ReceivePaymentUseCase.Command payment(String eventId, UUID paymentId, long cents) {
        return new ReceivePaymentUseCase.Command(
                eventId, paymentId, UUID.randomUUID(), MEMBER, MoneyCents.of(cents), NOW);
    }

    private static ReversePaymentUseCase.Command reversal(String eventId, UUID paymentId) {
        return new ReversePaymentUseCase.Command(eventId, UUID.randomUUID(), paymentId, UUID.randomUUID(), NOW);
    }

    private MoneyCents outstanding() {
        return memberDues.get(MEMBER).totalOutstanding();
    }

    @Test
    void issuesOneDuePerActiveMemberAndPeriod() {
        assertThat(ordinary.issue(YearMonth.of(2027, 1)).processed()).isEqualTo(3);
        ordinary.issue(YearMonth.of(2027, 1));

        assertThat(ports.dues())
                .hasSize(3)
                .allSatisfy(due -> assertThat(due.dueDate()).isEqualTo(LocalDate.of(2027, 1, 15)));
    }

    @Test
    void anExtraordinaryDueNeedsItsAssemblyAndIsIssuedOnce() {
        ExtraordinaryDueService service = new ExtraordinaryDueService(runs, issuer, ports.audit, clock);
        MinutesReference minutes = new MinutesReference("ASM-2027/001", LocalDate.of(2027, 2, 1));
        var command = new IssueExtraordinaryDueUseCase.Command(
                MoneyCents.of(500), LocalDate.of(2027, 3, 1), minutes, "board-1");

        assertThat(service.issue(command)).isEqualTo(new IssueExtraordinaryDueUseCase.Result(3, 0));
        assertThat(service.issue(command)).isEqualTo(new IssueExtraordinaryDueUseCase.Result(0, 3));
        assertThat(ports.dues()).extracting(Due::period).containsOnly("ASM-2027/001");
        assertThat(ports.audits()).anyMatch(a -> a.action().equals("ISSUE_EXTRAORDINARY_DUE"));

        assertThatThrownBy(() -> service.issue(new IssueExtraordinaryDueUseCase.Command(
                        MoneyCents.ZERO, LocalDate.of(2027, 3, 1), minutes, "board-1")))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> service.issue(new IssueExtraordinaryDueUseCase.Command(
                        MoneyCents.of(1),
                        LocalDate.of(2027, 3, 1),
                        new MinutesReference("ASM-2027/002", LocalDate.of(2027, 3, 1)),
                        "board-1")))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void flagsArrearsOncePerMember() {
        ordinary.issue(YearMonth.of(2027, 1));

        assertThat(sweep.evaluate(LocalDate.of(2027, 2, 10))).isEqualTo(3);
        assertThat(sweep.evaluate(LocalDate.of(2027, 2, 10))).isZero();

        assertThat(ports.events()).hasSize(3).allMatch(e -> e instanceof DomainEvent.MemberInArrears);
    }

    @Test
    void paysOldestFirstAndClearsArrears() {
        ordinary.issue(YearMonth.of(2027, 1));
        ordinary.issue(YearMonth.of(2027, 2));
        sweep.evaluate(LocalDate.of(2027, 2, 10));
        UUID paymentId = UUID.randomUUID();

        receive.receive(payment("evt-1", paymentId, 3_000));
        receive.receive(payment("evt-1", paymentId, 3_000));
        receive.receive(payment("evt-2", paymentId, 3_000));

        assertThat(outstanding()).isEqualTo(MoneyCents.of(1_000));
        assertThat(memberDues.get(MEMBER).dues()).extracting(Due::period).containsExactly("2027-02");
        assertThat(ports.events())
                .filteredOn(e -> e instanceof DomainEvent.ArrearsCleared)
                .hasSize(1);
        assertThat(ports.payments).hasSize(1);
    }

    @Test
    void aReversalRestoresTheDuesAndTheArrears() {
        ordinary.issue(YearMonth.of(2027, 1));
        sweep.evaluate(LocalDate.of(2027, 2, 10));
        UUID paymentId = UUID.randomUUID();
        receive.receive(payment("evt-1", paymentId, 2_000));
        ports.events.clear();

        ReversePaymentUseCase.Command command = reversal("evt-2", paymentId);
        reverse.reverse(command);
        reverse.reverse(command);

        assertThat(outstanding()).isEqualTo(MoneyCents.of(2_000));
        assertThat(ports.events())
                .satisfiesExactly(
                        first -> assertThat(first).isInstanceOf(DomainEvent.MemberInArrears.class),
                        second -> assertThat(second)
                                .isInstanceOfSatisfying(
                                        DomainEvent.PaymentReversalCompleted.class,
                                        done -> assertThat(done.completed()).isTrue()));
    }

    @Test
    void answersAReversalOfAnUnknownPaymentAsFailed() {
        reverse.reverse(reversal("evt-9", UUID.randomUUID()));

        assertThat(ports.events())
                .singleElement()
                .isInstanceOfSatisfying(DomainEvent.PaymentReversalCompleted.class, done -> {
                    assertThat(done.completed()).isFalse();
                    assertThat(done.errorCode()).isEqualTo("PAYMENT_NOT_FOUND");
                });
    }

    @Test
    void anUnknownMemberIsRejectedAndTheEventCanBeRetried() {
        var command = new ReceivePaymentUseCase.Command(
                "evt-5", UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), MoneyCents.of(1), NOW);

        assertThatThrownBy(() -> receive.receive(command)).isInstanceOf(DomainException.class);

        assertThat(ports.processed).doesNotContainKey("evt-5");
        assertThatThrownBy(() -> memberDues.get(UUID.randomUUID())).isInstanceOf(DomainException.class);
    }

    @Test
    void storesARevocationOnlyWhileItsTokensLive() {
        RevokedSessionPort sessions = Mockito.mock(RevokedSessionPort.class);
        RevokeSessionService service = new RevokeSessionService(sessions, ports.transactions, clock);

        service.revoke(new RevokeSessionUseCase.Command("sid-1", "sub", null));
        service.revoke(new RevokeSessionUseCase.Command(null, "sub", NOW));
        service.revoke(new RevokeSessionUseCase.Command("old", "sub", NOW.minus(Duration.ofHours(1))));

        Mockito.verify(sessions).save("sid-1", NOW.plus(Duration.ofMinutes(10)));
        Mockito.verify(sessions).saveSubject("sub", NOW, NOW.plus(Duration.ofMinutes(10)));
        Mockito.verifyNoMoreInteractions(sessions);
    }
}

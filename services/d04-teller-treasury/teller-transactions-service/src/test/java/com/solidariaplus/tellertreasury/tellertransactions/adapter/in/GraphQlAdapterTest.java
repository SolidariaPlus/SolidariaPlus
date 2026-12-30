package com.solidariaplus.tellertreasury.tellertransactions.adapter.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOpenSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.IssueWithdrawalCodeUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListMyReceiptsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListTransactionsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.ContributionDuesPort;
import com.solidariaplus.tellertreasury.tellertransactions.domain.DomainException;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MemberId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.MoneyCents;
import com.solidariaplus.tellertreasury.tellertransactions.domain.ReversalId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.SessionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.Subject;
import com.solidariaplus.tellertreasury.tellertransactions.domain.TransactionId;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.Viewer;
import com.solidariaplus.tellertreasury.tellertransactions.domain.member.ViewerRole;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.Folio;
import com.solidariaplus.tellertreasury.tellertransactions.domain.receipt.VerificationCode;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.Reversal;
import com.solidariaplus.tellertreasury.tellertransactions.domain.reversal.ReversalPolicy;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.SessionCashSummary;
import com.solidariaplus.tellertreasury.tellertransactions.domain.session.TillSession;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Purpose;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.Transaction;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItem;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionItems;
import com.solidariaplus.tellertreasury.tellertransactions.domain.transaction.TransactionOrigin;
import com.solidariaplus.tellertreasury.tellertransactions.domain.withdrawal.WithdrawalCode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {InboundAdapterTest.INBOUND, "spring.kafka.listener.auto-startup=false"})
@AutoConfigureMockMvc
class GraphQlAdapterTest extends InboundAdapterTest {

    private static final UUID MEMBER = UUID.fromString("01a0c40d-4880-707d-a8a4-fef90e013f3d");
    private static final Instant NOW = Instant.parse("2026-10-01T14:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper mapper;

    private ResultActions query(String role, String document) throws Exception {
        when(jwtDecoder.decode("token")).thenReturn(user(role, MEMBER.toString()));
        ResultActions response = mockMvc.perform(post("/graphql")
                .header("Authorization", "Bearer token")
                .header("traceparent", TRACEPARENT)
                .contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("query", document))));
        MvcResult result = response.andReturn();
        return result.getRequest().isAsyncStarted() ? mockMvc.perform(asyncDispatch(result)) : response;
    }

    private static Transaction pending() {
        TransactionOrigin origin = new TransactionOrigin(
                SessionId.random(),
                "ST-01",
                new Subject("user-1"),
                new MemberId(MEMBER),
                LocalDate.of(2026, 10, 1),
                NOW);
        TransactionItem item =
                new TransactionItem(UUID.randomUUID(), Purpose.ORDINARY_CONTRIBUTION, new MoneyCents(500), null);
        return Transaction.pending(
                TransactionId.random(), UUID.randomUUID(), origin, new TransactionItems(List.of(item)), null);
    }

    private static Transaction completed() {
        Transaction transaction = pending();
        transaction.complete(new Folio(2026, 1), VerificationCode.of(new byte[] {1}), NOW);
        return transaction;
    }

    private static String cashInput() {
        return "input: {idempotencyKey: \"" + UUID.randomUUID() + "\", memberId: \"" + MEMBER
                + "\", cashReceived: 500, items: [{purpose: ORDINARY_CONTRIBUTION, amount: 500}]}";
    }

    private static String withdrawalInput() {
        return "input: {idempotencyKey: \"" + UUID.randomUUID() + "\", memberId: \"" + MEMBER
                + "\", amount: 100, withdrawalCode: \"123456\"}";
    }

    @Test
    void theTellerRecordsCashOperations() throws Exception {
        Transaction receipt = completed();
        when(deposits.deposit(any())).thenReturn(receipt);
        when(collections.record(any())).thenReturn(receipt);
        when(withdrawals.record(any())).thenReturn(receipt);

        query("TELLER", "mutation { recordDeposit(" + cashInput() + ") { folio status total } }")
                .andExpect(jsonPath("$.data.recordDeposit.folio").value("001-000001"));
        query("TELLER", "mutation { recordCollection(" + cashInput() + ") { items { purpose amount } } }")
                .andExpect(jsonPath("$.data.recordCollection.items[0].amount").value(500));
        query("TELLER", "mutation { recordWithdrawal(" + withdrawalInput() + ") { recordedAt } }")
                .andExpect(jsonPath("$.data.recordWithdrawal.recordedAt").exists());
    }

    @Test
    void theTellerListsAndResendsTheirUnansweredOperations() throws Exception {
        Transaction unanswered = pending();
        unanswered.markUnresolved();
        when(listing.unresolvedOf(eq(new Subject("user-1")), any()))
                .thenReturn(List.of(new ListTransactionsUseCase.Row(unanswered, "****3f3d", null)));
        Transaction receipt = completed();
        when(resend.resend(unanswered.id(), new Subject("user-1"))).thenReturn(receipt);
        String mutation =
                "mutation { resendOperation(transactionId: \"" + unanswered.id().value() + "\") { folio } }";

        query("TELLER", "{ myUnresolvedOperations { memberReference receipt { status total } } }")
                .andExpect(jsonPath("$.data.myUnresolvedOperations[0].receipt.status")
                        .value("UNRESOLVED"));
        query("TELLER", mutation)
                .andExpect(jsonPath("$.data.resendOperation.folio").value("001-000001"));
        query("BOARD", mutation)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        query("MEMBER", "{ myUnresolvedOperations { memberReference } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
    }

    @Test
    void anUnresolvedOperationIsAnErrorWithItsIdentifier() throws Exception {
        Transaction transaction = pending();
        transaction.markUnresolved();
        AtomicReference<String> trace = new AtomicReference<>();
        doAnswer(invocation -> {
                    trace.set(currentTraceId());
                    return transaction;
                })
                .when(deposits)
                .deposit(any());

        query("TELLER", "mutation { recordDeposit(" + cashInput() + ") { folio } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("TELLER_OPERATION_UNRESOLVED"))
                .andExpect(jsonPath("$.errors[0].extensions.transactionId")
                        .value(transaction.id().value().toString()));

        assertThat(trace.get()).isEqualTo(TRACE_ID);
    }

    @Test
    void aReplayedRejectionIsNotAReceipt() throws Exception {
        Transaction failed = pending();
        failed.fail();
        when(collections.record(any())).thenReturn(failed);

        query("TELLER", "mutation { recordCollection(" + cashInput() + ") { folio } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("MEMBER_NOT_ELIGIBLE"));
    }

    @Test
    void mapsBrokenRulesAndUnexpectedFailures() throws Exception {
        when(withdrawals.record(any()))
                .thenThrow(new DomainException(DomainException.Code.RATE_LIMITED, "Blocked"))
                .thenThrow(new IllegalStateException("secret detail"));
        String mutation = "mutation { recordWithdrawal(" + withdrawalInput() + ") { folio } }";

        query("TELLER", mutation)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("RATE_LIMITED"));
        query("TELLER", mutation)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("DEPENDENCY_UNAVAILABLE"))
                .andExpect(jsonPath("$.errors[0].message").value("Internal error"));
    }

    @Test
    void onlyTheBoardAuthorizesAndOnlyTheTellerRequests() throws Exception {
        Reversal reversal = Reversal.request(
                ReversalId.random(),
                completed(),
                "Wrong amount",
                new Subject("teller-2"),
                new ReversalPolicy(Duration.ofHours(1)),
                NOW);
        when(requests.request(any(), eq("Wrong amount"), eq(new Subject("user-1"))))
                .thenReturn(reversal);
        when(authorizations.authorize(any(), eq(new Subject("user-1")))).thenReturn(reversal);
        String request = "mutation { requestReversal(transactionId: \"" + UUID.randomUUID()
                + "\", reason: \"Wrong amount\") { status reason } }";
        String authorize = "mutation { authorizeReversal(reversalId: \"" + UUID.randomUUID() + "\") { reversalId } }";

        query("BOARD", request)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        query("TELLER", authorize)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        verifyNoInteractions(requests, authorizations);
        query("TELLER", request)
                .andExpect(jsonPath("$.data.requestReversal.status").value("REQUESTED"));
        query("BOARD", authorize)
                .andExpect(jsonPath("$.data.authorizeReversal.reversalId").exists());
    }

    @Test
    void aMemberListsTheirOwnReceipts() throws Exception {
        when(myReceipts.receipts(new MemberId(MEMBER), 20, null))
                .thenReturn(new ListMyReceiptsUseCase.Receipts(List.of(completed()), "cursor", true));
        String list = "{ myReceipts { nodes { folio kind } endCursor hasNextPage } }";

        query("MEMBER", list)
                .andExpect(jsonPath("$.data.myReceipts.nodes[0].kind").value("OPERATION"))
                .andExpect(jsonPath("$.data.myReceipts.hasNextPage").value(true));
        query("TELLER", list).andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        query("BOARD", list).andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
    }

    @Test
    void theTellerReadsTheirOpenSession() throws Exception {
        TillSession till = TillSession.open(
                SessionId.random(),
                new Subject("user-1"),
                "ST-01",
                new MoneyCents(200_000),
                LocalDate.of(2026, 10, 1),
                NOW);
        when(openSessions.open(new Subject("user-1")))
                .thenReturn(Optional.of(new GetOpenSessionUseCase.OpenSession(
                        till,
                        new SessionCashSummary(500, 100, 0, 400, 2, 1),
                        new MoneyCents(200_400),
                        new MoneyCents(200_000))))
                .thenReturn(Optional.empty());
        String fields = "{ myOpenSession { stationId businessDate openingCash received paidOut reversed"
                + " cashOnHand unresolved singleOperationLimit } }";

        query("TELLER", fields)
                .andExpect(jsonPath("$.data.myOpenSession.stationId").value("ST-01"))
                .andExpect(jsonPath("$.data.myOpenSession.cashOnHand").value(200_400))
                .andExpect(jsonPath("$.data.myOpenSession.unresolved").value(1));
        query("TELLER", fields).andExpect(jsonPath("$.data.myOpenSession").value(nullValue()));
        query("BOARD", fields).andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        query("MEMBER", fields)
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
    }

    @Test
    void theWithdrawalCodeBelongsToTheMemberOfTheToken() throws Exception {
        when(codes.issue(new MemberId(MEMBER)))
                .thenReturn(new IssueWithdrawalCodeUseCase.IssuedCode(new WithdrawalCode("123456"), NOW));

        query("MEMBER", "mutation { issueWithdrawalCode { code expiresAt } }")
                .andExpect(jsonPath("$.data.issueWithdrawalCode.code").value("123456"));
        query("TELLER", "mutation { issueWithdrawalCode { code } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
    }

    @Test
    void readsReceiptsAsTheCaller() throws Exception {
        Transaction transaction = completed();
        when(receipts.receipt(new Folio(2026, 1), new Viewer(ViewerRole.MEMBER, new MemberId(MEMBER))))
                .thenReturn(transaction);
        when(verification.verify(eq(new Folio(2026, 1)), eq(new MoneyCents(500)), eq("01"), any(Viewer.class)))
                .thenReturn(true);

        query("MEMBER", "{ receipt(folio: \"001-000001\") { verificationCode } }")
                .andExpect(jsonPath("$.data.receipt.verificationCode").value("01"));
        query("TELLER", "{ verifyReceipt(folio: \"001-000001\", total: 500, verificationCode: \"01\") }")
                .andExpect(jsonPath("$.data.verifyReceipt").value(true));
        query("BOARD", "{ receipt(folio: \"001-000001\") { folio } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        query("TELLER", "{ receipt(folio: \"nope\") { folio } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("VALIDATION_FAILED"));
    }

    @Test
    void summarisesAndListsForTheTellerAndTheBoard() throws Exception {
        UUID session = UUID.randomUUID();
        when(summaries.summary(new SessionId(session))).thenReturn(new SessionCashSummary(100, 300, 0, -200, 2, 0));
        when(listing.list(any(), anyInt(), isNull(), eq(new Viewer(ViewerRole.TELLER, null))))
                .thenReturn(new ListTransactionsUseCase.Page(
                        List.of(new ListTransactionsUseCase.Row(completed(), "****3f3d", null)), "cursor", false));

        query("BOARD", "{ sessionCashSummary(sessionId: \"" + session + "\") { net } }")
                .andExpect(jsonPath("$.data.sessionCashSummary.net").value(-200));
        query(
                        "TELLER",
                        "{ transactions(filter: {sessionId: \"" + session
                                + "\"}) { nodes { memberReference } hasNextPage } }")
                .andExpect(
                        jsonPath("$.data.transactions.nodes[0].memberReference").value("****3f3d"));
        query("MEMBER", "{ sessionCashSummary(sessionId: \"" + session + "\") { net } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        verify(listing).list(any(), eq(20), isNull(), any());
    }

    @Test
    void showsTheDuesOfAMemberToTheTeller() throws Exception {
        MemberId member = new MemberId(MEMBER);
        var due = new ContributionDuesPort.Due(
                UUID.randomUUID(), "ORDINARY", "2026-10", LocalDate.of(2026, 10, 15), new MoneyCents(500));
        when(outstanding.dues(member))
                .thenReturn(new ContributionDuesPort.OutstandingDues(member, List.of(due), new MoneyCents(500)));

        query("TELLER", "{ outstandingDues(memberId: \"" + MEMBER + "\") { dues { dueDate } totalOutstanding } }")
                .andExpect(jsonPath("$.data.outstandingDues.dues[0].dueDate").value("2026-10-15"));
    }

    @Test
    void aRevokedSessionIsRejected() throws Exception {
        when(revokedSessions.isRevoked(any(), any(), any())).thenReturn(true);
        when(jwtDecoder.decode("token")).thenReturn(user("TELLER", MEMBER.toString()));

        mockMvc.perform(post("/graphql").header("Authorization", "Bearer token"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(receipts);
    }
}

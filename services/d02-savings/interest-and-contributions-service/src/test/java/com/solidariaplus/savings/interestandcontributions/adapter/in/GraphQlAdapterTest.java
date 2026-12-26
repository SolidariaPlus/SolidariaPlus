package com.solidariaplus.savings.interestandcontributions.adapter.in;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueExtraordinaryDueUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.SetInterestRateUseCase;
import com.solidariaplus.savings.interestandcontributions.domain.DomainException;
import com.solidariaplus.savings.interestandcontributions.domain.MoneyCents;
import com.solidariaplus.savings.interestandcontributions.domain.arrears.ArrearsStatus;
import com.solidariaplus.savings.interestandcontributions.domain.dues.Due;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestRate;
import com.solidariaplus.savings.interestandcontributions.domain.interest.InterestReconciliation;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
        properties = {
            InboundAdapterTest.INBOUND,
            "spring.grpc.server.port=0",
            "spring.kafka.listener.auto-startup=false"
        })
@AutoConfigureMockMvc
class GraphQlAdapterTest extends InboundAdapterTest {

    private static final UUID MEMBER = new UUID(0, 1);
    private static final String DUES = "{ dueId dueType outstanding dueDate }";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper mapper;

    private ResultActions query(String role, String document) throws Exception {
        when(jwtDecoder.decode("token")).thenReturn(user(role, MEMBER.toString()));
        ResultActions response = mockMvc.perform(post("/graphql")
                .header("Authorization", "Bearer token")
                .contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("query", document))));
        MvcResult result = response.andReturn();
        return result.getRequest().isAsyncStarted() ? mockMvc.perform(asyncDispatch(result)) : response;
    }

    private void memberHasOneDue() {
        Due due = Due.ordinary(
                UUID.randomUUID(), MEMBER, YearMonth.of(2027, 1), MoneyCents.of(500), LocalDate.of(2027, 1, 15));
        when(memberDues.get(MEMBER))
                .thenReturn(new GetMemberDuesUseCase.MemberDues(
                        List.of(due), MoneyCents.of(500), ArrearsStatus.clear(MEMBER)));
    }

    @Test
    void aMemberSeesTheDuesOfTheTokenOnly() throws Exception {
        memberHasOneDue();

        query("MEMBER", "{ myDues { totalOutstanding arrears { inArrears } dues " + DUES + " } }")
                .andExpect(jsonPath("$.data.myDues.totalOutstanding").value(500))
                .andExpect(jsonPath("$.data.myDues.dues[0].dueDate").value("2027-01-15"));
        query("MEMBER", "{ dues(memberId: \"" + UUID.randomUUID() + "\") { totalOutstanding } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
    }

    @Test
    void theTellerAsksByMemberAndAnUnknownOneIsReported() throws Exception {
        when(memberDues.get(MEMBER))
                .thenThrow(new DomainException(DomainException.Code.MEMBER_NOT_FOUND, "Unknown member"));

        query("TELLER", "{ dues(memberId: \"" + MEMBER + "\") { totalOutstanding } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("MEMBER_NOT_FOUND"));
    }

    @Test
    void theBoardSetsRatesAndIssuesExtraordinaryDues() throws Exception {
        InterestRate rate = new InterestRate(
                "SAVINGS", new BigDecimal("0.0365"), LocalDate.of(2027, 1, 1), Instant.parse("2027-01-01T00:00:00Z"));
        when(setRate.set(any(SetInterestRateUseCase.Command.class))).thenReturn(rate);
        when(listRates.list(null)).thenReturn(List.of(rate));
        when(extraordinaryDue.issue(any())).thenReturn(new IssueExtraordinaryDueUseCase.Result(3, 0));
        String set = "mutation { setInterestRate(input: {productCode: \"SAVINGS\", annualRate: \"0.0365\","
                + " effectiveFrom: \"2027-01-01\"}) { annualRate setAt } }";

        query("BOARD", set)
                .andExpect(jsonPath("$.data.setInterestRate.annualRate").exists());
        query("BOARD", "{ interestRates { productCode effectiveFrom } }")
                .andExpect(jsonPath("$.data.interestRates[0].productCode").value("SAVINGS"));
        query(
                        "BOARD",
                        "mutation { issueExtraordinaryDue(input: {amount: 500, dueDate: \"2027-03-01\","
                                + " minutesNumber: \"ASM-2027/001\", minutesDate: \"2027-02-01\"}) { issuedCount } }")
                .andExpect(jsonPath("$.data.issueExtraordinaryDue.issuedCount").value(3));

        verify(setRate)
                .set(new SetInterestRateUseCase.Command(
                        "SAVINGS", new BigDecimal("0.0365"), LocalDate.of(2027, 1, 1), "user-1"));
    }

    @Test
    void rejectsABadMinutesReferenceAndAMutationWithoutTheRole() throws Exception {
        query(
                        "BOARD",
                        "mutation { issueExtraordinaryDue(input: {amount: 500, dueDate: \"2027-03-01\","
                                + " minutesNumber: \"x\", minutesDate: \"2027-02-01\"}) { issuedCount } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("INVALID_MINUTES_REFERENCE"));
        query(
                        "TELLER",
                        "mutation { setInterestRate(input: {productCode: \"SAVINGS\", annualRate: \"0.01\","
                                + " effectiveFrom: \"2027-01-01\"}) { annualRate } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("FORBIDDEN"));
        verifyNoInteractions(extraordinaryDue, setRate);
    }

    @Test
    void theAccountantReconcilesAMonth() throws Exception {
        when(reconciliation.reconcile(YearMonth.of(2027, 1)))
                .thenReturn(new InterestReconciliation(
                        YearMonth.of(2027, 1), new BigDecimal("49.6"), MoneyCents.of(50), 5));

        query("ACCOUNTANT", "{ interestReconciliation(periodMonth: \"2027-01\") { credited withinTolerance } }")
                .andExpect(jsonPath("$.data.interestReconciliation.withinTolerance")
                        .value(true));
        query("ACCOUNTANT", "{ interestReconciliation(periodMonth: \"january\") { credited } }")
                .andExpect(jsonPath("$.errors[0].extensions.code").value("VALIDATION_FAILED"));
    }

    @Test
    void aRevokedSessionIsRejected() throws Exception {
        when(revokedSessions.isRevoked(any(), any(), any())).thenReturn(true);
        when(jwtDecoder.decode("token")).thenReturn(user("MEMBER", MEMBER.toString()));

        mockMvc.perform(post("/graphql").header("Authorization", "Bearer token"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(memberDues);
    }
}

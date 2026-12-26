package com.solidariaplus.savings.interestandcontributions.adapter.in;

import com.solidariaplus.savings.interestandcontributions.application.port.in.EvaluateArrearsUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetInterestReconciliationUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.GetMemberDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueExtraordinaryDueUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.IssueOrdinaryDuesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ListInterestRatesUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReceivePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReplicateMemberUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.ReversePaymentUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunDailyAccrualUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.RunMonthlyCreditUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.in.SetInterestRateUseCase;
import com.solidariaplus.savings.interestandcontributions.application.port.output.RevokedSessionPort;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The inbound adapters switched on, with every use case mocked. */
@ActiveProfiles("nodb")
public abstract class InboundAdapterTest {

    public static final String INBOUND = "solidaria.contributions.inbound.enabled=true";

    @MockitoBean
    protected EvaluateArrearsUseCase evaluateArrears;

    @MockitoBean
    protected GetInterestReconciliationUseCase reconciliation;

    @MockitoBean
    protected GetMemberDuesUseCase memberDues;

    @MockitoBean
    protected IssueExtraordinaryDueUseCase extraordinaryDue;

    @MockitoBean
    protected IssueOrdinaryDuesUseCase ordinaryDues;

    @MockitoBean
    protected ListInterestRatesUseCase listRates;

    @MockitoBean
    protected ReceivePaymentUseCase receivePayment;

    @MockitoBean
    protected ReplicateMemberUseCase replicateMember;

    @MockitoBean
    protected ReversePaymentUseCase reversePayment;

    @MockitoBean
    protected RevokeSessionUseCase revokeSession;

    @MockitoBean
    protected RunDailyAccrualUseCase dailyAccrual;

    @MockitoBean
    protected RunMonthlyCreditUseCase monthlyCredit;

    @MockitoBean
    protected SetInterestRateUseCase setRate;

    @MockitoBean
    protected RevokedSessionPort revokedSessions;

    @MockitoBean(name = "solidariaJwtDecoder")
    protected JwtDecoder jwtDecoder;

    protected static Jwt token(Map<String, Object> claims) {
        return new Jwt("token", Instant.now(), Instant.now().plusSeconds(60), Map.of("alg", "ES256"), claims);
    }

    protected static Jwt user(String role, String memberId) {
        return token(Map.of("sub", "user-1", "sid", "sid-1", "roles", List.of(role), "mid", memberId));
    }
}

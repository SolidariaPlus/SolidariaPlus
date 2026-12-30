package com.solidariaplus.tellertreasury.tellertransactions.adapter.in;

import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ApplyReversalReplyUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.AuthorizeReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOpenSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetOutstandingDuesUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.GetSessionCashSummaryUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.IssueWithdrawalCodeUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListMyReceiptsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ListTransactionsUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordCollectionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordDepositUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RecordWithdrawalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ReplicateSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RequestReversalUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResendOperationUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.ResolveUncertainUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.RevokeSessionUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.in.VerifyReceiptUseCase;
import com.solidariaplus.tellertreasury.tellertransactions.application.port.output.RevokedSessionPort;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The inbound adapters switched on, with every use case mocked. */
@ActiveProfiles("nodb")
public abstract class InboundAdapterTest {

    public static final String INBOUND = "solidaria.teller.inbound.enabled=true";
    public static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
    public static final String TRACEPARENT = "00-" + TRACE_ID + "-00f067aa0ba902b7-01";

    @MockitoBean
    protected ResendOperationUseCase resend;

    @MockitoBean
    protected ResolveUncertainUseCase resolver;

    @MockitoBean
    protected ApplyReversalReplyUseCase replies;

    @MockitoBean
    protected AuthorizeReversalUseCase authorizations;

    @MockitoBean
    protected ListMyReceiptsUseCase myReceipts;

    @MockitoBean
    protected GetOpenSessionUseCase openSessions;

    @MockitoBean
    protected GetOutstandingDuesUseCase outstanding;

    @MockitoBean
    protected GetReceiptUseCase receipts;

    @MockitoBean
    protected GetSessionCashSummaryUseCase summaries;

    @MockitoBean
    protected IssueWithdrawalCodeUseCase codes;

    @MockitoBean
    protected ListTransactionsUseCase listing;

    @MockitoBean
    protected RecordCollectionUseCase collections;

    @MockitoBean
    protected RecordDepositUseCase deposits;

    @MockitoBean
    protected RecordWithdrawalUseCase withdrawals;

    @MockitoBean
    protected ReplicateSessionUseCase replicate;

    @MockitoBean
    protected RequestReversalUseCase requests;

    @MockitoBean
    protected RevokeSessionUseCase revoke;

    @MockitoBean
    protected VerifyReceiptUseCase verification;

    @MockitoBean
    protected RevokedSessionPort revokedSessions;

    @MockitoBean(name = "solidariaJwtDecoder")
    protected JwtDecoder jwtDecoder;

    @Autowired
    private Tracer tracer;

    protected String currentTraceId() {
        Span span = tracer.currentSpan();
        return span == null ? null : span.context().traceId();
    }

    protected static Jwt user(String role, String memberId) {
        return new Jwt(
                "token",
                Instant.now(),
                Instant.now().plusSeconds(60),
                Map.of("alg", "ES256"),
                Map.of("sub", "user-1", "sid", "sid-1", "roles", List.of(role), "mid", memberId));
    }
}

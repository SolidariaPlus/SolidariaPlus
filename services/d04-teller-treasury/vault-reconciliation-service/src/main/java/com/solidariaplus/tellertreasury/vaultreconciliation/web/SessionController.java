package com.solidariaplus.tellertreasury.vaultreconciliation.web;

import com.solidariaplus.tellertreasury.vaultreconciliation.model.CashCount;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.SessionStatus;
import com.solidariaplus.tellertreasury.vaultreconciliation.model.TillSession;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.SessionClosingService;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.SessionCommandService;
import com.solidariaplus.tellertreasury.vaultreconciliation.service.SessionQueryService;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

/** Till of the teller who signs the request. */
@Controller
@PreAuthorize("hasRole('TELLER')")
public class SessionController {

    private final SessionCommandService commands;
    private final SessionClosingService closing;
    private final SessionQueryService queries;

    public SessionController(
            SessionCommandService commands, SessionClosingService closing, SessionQueryService queries) {
        this.commands = commands;
        this.closing = closing;
        this.queries = queries;
    }

    /** {@code TillSession} of the schema. */
    public record TillSessionView(
            UUID sessionId,
            String stationId,
            String tellerSub,
            SessionStatus status,
            LocalDate businessDate,
            long openingCash,
            long expectedCash,
            Long countedCash,
            Long difference,
            OffsetDateTime openedAt,
            OffsetDateTime closedAt) {

        static TillSessionView of(TillSession session) {
            return new TillSessionView(
                    session.sessionId(),
                    session.stationId(),
                    session.tellerSub(),
                    session.status(),
                    session.businessDate(),
                    session.openingCashCents(),
                    session.expectedCashCents(),
                    session.countedCashCents(),
                    session.differenceCents(),
                    utc(session.openedAt()),
                    utc(session.closedAt()));
        }

        private static OffsetDateTime utc(Instant instant) {
            return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
        }
    }

    @QueryMapping
    public TillSessionView currentSession(Principal principal) {
        return queries.current(principal.getName()).map(TillSessionView::of).orElse(null);
    }

    @MutationMapping
    public TillSessionView openSession(
            @Argument String stationId, @Argument List<CashCount.Line> count, Principal principal) {
        return TillSessionView.of(commands.open(principal.getName(), stationId, CashCount.of(count)));
    }

    @MutationMapping
    public TillSessionView closeSession(
            @Argument UUID sessionId,
            @Argument List<CashCount.Line> count,
            @Argument String justification,
            @AuthenticationPrincipal Jwt jwt) {
        return TillSessionView.of(
                closing.close(jwt.getSubject(), sessionId, CashCount.of(count), justification, jwt.getTokenValue()));
    }
}

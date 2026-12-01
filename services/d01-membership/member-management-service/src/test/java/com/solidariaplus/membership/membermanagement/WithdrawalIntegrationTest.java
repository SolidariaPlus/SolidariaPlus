package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.JsonNode;

/** Voluntary withdrawal with dual control (RF-01-14, RF-01-15, RN-01-09). */
class WithdrawalIntegrationTest extends AcceptanceTestBase {
    private static final String REQUEST = """
            mutation($input: RequestWithdrawalInput!) {
              requestWithdrawal(input: $input) { settlementId netCents status requestedAt authorizedAt }
            }""";
    private static final String AUTHORIZE =
            "mutation($id: UUID!) { authorizeWithdrawal(settlementId: $id) { status authorizedAt } }";

    @Autowired
    private ExecutionGraphQlService graphQl;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void settlesAndWithdrawsWithTwoDifferentBoardMembers() {
        UUID memberId = activeMember();
        UUID requester = Uuids.v7();

        GraphQlTester.Response requested = request(requester, memberId, 100_000, 30_000);
        requested.path("requestWithdrawal.netCents").entity(Long.class).isEqualTo(70_000L);
        UUID settlementId = requested
                .path("requestWithdrawal.settlementId")
                .entity(UUID.class)
                .get();
        assertThat(restrictions(memberId)).containsExactly("SETTLEMENT_IN_PROGRESS");
        assertThat(codes(request(requester, memberId, 1, 0))).containsExactly("MEMBER_NOT_ELIGIBLE");
        assertThat(codes(authorize(requester, settlementId))).containsExactly("SAME_PERSON_NOT_ALLOWED");
        assertThat(status(memberId)).isEqualTo("ACTIVE");

        authorize(Uuids.v7(), settlementId)
                .path("authorizeWithdrawal.status")
                .entity(String.class)
                .isEqualTo("COMPLETED");

        assertThat(status(memberId)).isEqualTo("WITHDRAWN");
        assertThat(restrictions(memberId)).containsExactly("WITHDRAWN");
        List<JsonNode> ended = jdbc
                .sql("SELECT payload FROM outbox WHERE event_type = 'MembershipEnded' AND event_key = ?")
                .param(memberId.toString())
                .query(String.class)
                .list()
                .stream()
                .map(mapper::readTree)
                .toList();
        assertThat(ended).hasSize(1);
        assertThat(ended.getFirst().path("data").path("endType").asString()).isEqualTo("WITHDRAWN");
        assertThat(codes(authorize(Uuids.v7(), settlementId))).containsExactly("MEMBER_NOT_ELIGIBLE");
    }

    @Test
    void blocksADeficitAndUnknownSettlements() {
        UUID memberId = activeMember();

        assertThat(codes(request(Uuids.v7(), memberId, 30_000, 100_000)))
                .containsExactly("SETTLEMENT_OBLIGATIONS_EXCEED_POSITION");
        assertThat(restrictions(memberId)).isEmpty();
        assertThat(codes(request(Uuids.v7(), candidate().memberId(), 1, 0))).containsExactly("MEMBER_NOT_ELIGIBLE");
        assertThat(codes(authorize(Uuids.v7(), Uuids.v7()))).containsExactly("NOT_FOUND");
    }

    private List<String> restrictions(UUID memberId) {
        return jdbc.sql("SELECT restriction FROM eligibility_restrictions WHERE member_id = ?")
                .param(memberId)
                .query(String.class)
                .list();
    }

    private GraphQlTester.Response request(UUID board, UUID memberId, long position, long obligations) {
        return as(board)
                .document(REQUEST)
                .variable(
                        "input",
                        Map.of("memberId", memberId, "positionCents", position, "obligationsCents", obligations))
                .execute();
    }

    private GraphQlTester.Response authorize(UUID board, UUID settlementId) {
        return as(board).document(AUTHORIZE).variable("id", settlementId).execute();
    }

    private GraphQlTester as(UUID subject) {
        Jwt token = Jwt.withTokenValue("test")
                .header("alg", "ES256")
                .subject(subject.toString())
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_BOARD"))));
        return ExecutionGraphQlServiceTester.create(graphQl);
    }

    private static List<String> codes(GraphQlTester.Response response) {
        List<String> codes = new ArrayList<>();
        response.errors()
                .satisfy(errors -> errors.forEach(
                        error -> codes.add(String.valueOf(error.getExtensions().get("code")))));
        return codes;
    }
}

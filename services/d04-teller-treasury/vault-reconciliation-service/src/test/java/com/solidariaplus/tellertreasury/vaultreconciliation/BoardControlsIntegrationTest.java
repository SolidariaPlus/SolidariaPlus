package com.solidariaplus.tellertreasury.vaultreconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class BoardControlsIntegrationTest extends GraphQlApiTest {

    private static final String CASH = "{valueCents: 100, quantity: 10}";

    @Test
    void acknowledgesADifferenceOnce() throws Exception {
        UUID difference = shortage("ack");

        JsonNode answer = acknowledge("chair.BOARD", difference);

        JsonNode acknowledged = answer.path("data").path("acknowledgeDifference");
        assertThat(acknowledged.path("type").asString()).isEqualTo("SHORTAGE");
        assertThat(acknowledged.path("amount").asLong()).isEqualTo(100);
        assertThat(acknowledged.path("note").asString()).isEqualTo("seen");
        assertThat(acknowledged.path("acknowledgedAt").asString()).isNotBlank();
        assertThat(jdbc.sql("SELECT s.status FROM till_sessions s JOIN session_differences d USING (session_id)"
                                + " WHERE d.difference_id = :id")
                        .param("id", difference)
                        .query(String.class)
                        .single())
                .isEqualTo("ACKNOWLEDGED");
        assertThat(code(acknowledge("chair.BOARD", difference))).isEqualTo("ALREADY_RESOLVED");
    }

    @Test
    void refusesTheTellerWhoAcknowledgesTheirOwnDifference() throws Exception {
        UUID difference = shortage("judge");

        assertThat(code(acknowledge("judge.BOARD", difference))).isEqualTo("SAME_PERSON_NOT_ALLOWED");
    }

    @Test
    void opensWithAPendingDifferenceOnlyOncePerAuthorization() throws Exception {
        shortage("blocked");
        assertThat(code(open("blocked", CASH))).isEqualTo("OPENING_AUTHORIZATION_REQUIRED");

        assertThat(code(authorizeOpening("blocked.BOARD", "blocked"))).isEqualTo("SAME_PERSON_NOT_ALLOWED");
        assertThat(authorizeOpening("chair.BOARD", "blocked")
                        .path("data")
                        .path("authorizeOpening")
                        .path("tellerSub")
                        .asString())
                .isEqualTo("blocked");
        assertThat(code(authorizeOpening("chair.BOARD", "blocked"))).isEqualTo("ALREADY_RESOLVED");

        JsonNode session = open("blocked", CASH).path("data").path("openSession");
        assertThat(session.path("status").asString()).isEqualTo("OPEN");
        close("blocked", session, CASH, null);
        assertThat(code(open("blocked", CASH))).isEqualTo("OPENING_AUTHORIZATION_REQUIRED");
    }

    @Test
    void asksForANewAuthorizationAfterANewDifference() throws Exception {
        UUID first = shortage("repeat");
        authorizeOpening("chair.BOARD", "repeat");
        // The difference is acknowledged, so the authorization is not used
        acknowledge("chair.BOARD", first);
        shortage("repeat");

        assertThat(code(open("repeat", CASH))).isEqualTo("OPENING_AUTHORIZATION_REQUIRED");
    }

    @Test
    void authorizesAnOpeningOnlyWhenADifferenceIsPending() throws Exception {
        assertThat(code(authorizeOpening("chair.BOARD", "clean"))).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void movesTheVaultOnlyWhenAnotherPersonAuthorizesTheAdjustment() throws Exception {
        long before = vaultBalance();
        JsonNode requested = request("asker.TELLER", "IN", 5_000).path("data").path("requestVaultAdjustment");
        UUID adjustment = UUID.fromString(requested.path("adjustmentId").asString());
        assertThat(requested.path("status").asString()).isEqualTo("REQUESTED");
        assertThat(vaultBalance()).isEqualTo(before);
        assertThat(graphql("chair.BOARD", "{ pendingVaultAdjustments { adjustmentId } }")
                        .path("data")
                        .path("pendingVaultAdjustments")
                        .toString())
                .contains(adjustment.toString());

        assertThat(code(authorize("asker.BOARD", adjustment))).isEqualTo("SAME_PERSON_NOT_ALLOWED");
        JsonNode authorized = authorize("chair.BOARD", adjustment).path("data").path("authorizeVaultAdjustment");

        assertThat(authorized.path("status").asString()).isEqualTo("AUTHORIZED");
        assertThat(authorized.path("authorizedBySub").asString()).isEqualTo("chair");
        assertThat(vaultBalance()).isEqualTo(before + 5_000);
        assertThat(jdbc.sql("SELECT reason || ' ' || change_cents FROM vault_movements WHERE reference_id = :id")
                        .param("id", adjustment)
                        .query(String.class)
                        .single())
                .isEqualTo("ADJUSTMENT_IN 5000");
        assertThat(code(authorize("other.BOARD", adjustment))).isEqualTo("ALREADY_RESOLVED");
        assertThat(vaultBalance()).isEqualTo(before + 5_000);
    }

    @Test
    void takesCashOutOnlyIfTheVaultHoldsIt() throws Exception {
        long before = vaultBalance();
        UUID tooMuch = adjustmentId(request("asker.TELLER", "OUT", before + 1));
        UUID some = adjustmentId(request("asker.TELLER", "OUT", 100));

        assertThat(code(authorize("chair.BOARD", tooMuch))).isEqualTo("INSUFFICIENT_VAULT_FUNDS");
        authorize("chair.BOARD", some);

        assertThat(vaultBalance()).isEqualTo(before - 100);
    }

    @Test
    void rejectsAnAdjustmentWithoutAmountOrReason() throws Exception {
        assertThat(code(request("asker.TELLER", "IN", 0))).isEqualTo("VALIDATION_FAILED");
        assertThat(code(graphql(
                        "asker.TELLER",
                        "mutation { requestVaultAdjustment(direction: IN, amount: 1, reason: \" \")"
                                + " { adjustmentId } }")))
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void keepsEachControlForItsRole() throws Exception {
        UUID any = UUID.randomUUID();

        assertThat(code(acknowledge("someone.TELLER", any))).isEqualTo("FORBIDDEN");
        assertThat(code(authorizeOpening("someone.TELLER", "x"))).isEqualTo("FORBIDDEN");
        assertThat(code(authorize("someone.TELLER", any))).isEqualTo("FORBIDDEN");
        assertThat(code(request("someone.BOARD", "IN", 1))).isEqualTo("FORBIDDEN");
        assertThat(code(graphql("someone.TELLER", "{ pendingVaultAdjustments { adjustmentId } }")))
                .isEqualTo("FORBIDDEN");
    }

    /** A session of the teller that closes 100 cents short. */
    private UUID shortage(String teller) throws Exception {
        if (current(teller).isNull() && code(open(teller, CASH)).equals("OPENING_AUTHORIZATION_REQUIRED")) {
            authorizeOpening("chair.BOARD", teller);
            open(teller, CASH);
        }
        JsonNode session = current(teller);
        close(teller, session, "{valueCents: 100, quantity: 9}", "a coin fell");
        return jdbc.sql("SELECT difference_id FROM session_differences WHERE session_id = :id")
                .param("id", id(session))
                .query(UUID.class)
                .single();
    }

    private JsonNode acknowledge(String token, UUID difference) throws Exception {
        return graphql(
                token,
                "mutation { acknowledgeDifference(differenceId: \"" + difference + "\", note: \"seen\")"
                        + " { differenceId type amount note acknowledgedAt } }");
    }

    private JsonNode authorizeOpening(String token, String teller) throws Exception {
        return graphql(
                token,
                "mutation { authorizeOpening(tellerSub: \"" + teller + "\", reason: \"cover the shift\")"
                        + " { authorizationId tellerSub } }");
    }

    private JsonNode request(String token, String direction, long amount) throws Exception {
        return graphql(
                token,
                "mutation { requestVaultAdjustment(direction: " + direction + ", amount: " + amount
                        + ", reason: \"bank run\") { adjustmentId status } }");
    }

    private JsonNode authorize(String token, UUID adjustment) throws Exception {
        return graphql(
                token,
                "mutation { authorizeVaultAdjustment(adjustmentId: \"" + adjustment + "\")"
                        + " { status authorizedBySub } }");
    }

    private static UUID adjustmentId(JsonNode answer) {
        return UUID.fromString(answer.path("data")
                .path("requestVaultAdjustment")
                .path("adjustmentId")
                .asString());
    }
}

package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.solidariaplus.membership.membermanagement.application.query.MemberQueryService;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** KAN-70: concurrency, cache consistency and storage failures of the member aggregate. */
@AutoConfigureMockMvc
class PersistenceIntegrationTest extends AcceptanceTestBase {

    @Autowired
    private MemberQueryService queries;

    @Autowired
    private StringRedisTemplate valkey;

    @Autowired
    private MockMvc mvc;

    @Test
    void serializesConcurrentChangesOfOneMemberWithoutLosingAny() throws Exception {
        UUID memberId = activeMember();
        int before = queries.eligibility(memberId).version();

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<?>> changes = List.of(
                    pool.submit(
                            () -> signals.restrictionReported(Uuids.v7(), memberId, Restriction.CONTRIBUTION_ARREARS)),
                    pool.submit(
                            () -> signals.restrictionReported(Uuids.v7(), memberId, Restriction.CREDIT_DELINQUENCY)));
            for (Future<?> change : changes) {
                change.get();
            }
        }

        assertThat(queries.member(memberId).eligibility().version()).isEqualTo(before + 2);
        // The cached copy is the newest one, whatever order the two commits finished in.
        assertThat(queries.eligibility(memberId))
                .usingRecursiveComparison()
                .ignoringFields("effectiveAt")
                .isEqualTo(queries.member(memberId).eligibility());
    }

    @Test
    void cachesEligibilityWithATtlAndWithoutPersonalData() {
        UUID memberId = activeMember();
        String key = "mm:elig:" + memberId;

        assertThat(valkey.getExpire(key)).isBetween(1L, 60L);
        assertThat(valkey.opsForValue().get(key)).doesNotContain("Synthetic", "synthetic@example.ec", "0990000000");

        lifecycle.suspend(memberId);

        assertThat(queries.eligibility(memberId).canTransact()).isFalse();
    }

    @Test
    void reportsAStorageFailureAsAnErrorAndChangesNothing() throws Exception {
        UUID memberId = activeMember();
        String token = accessToken(Uuids.v7(), "storage-failure", List.of("BOARD"), null);
        String body = "{\"query\":\"mutation { suspendMember(memberId: \\\"" + memberId + "\\\") { memberId } }\"}";
        jdbc.sql("CREATE FUNCTION reject_outbox_kan70() RETURNS trigger LANGUAGE plpgsql AS "
                        + "$$ BEGIN RAISE EXCEPTION 'storage unavailable'; END $$")
                .update();
        jdbc.sql("CREATE TRIGGER reject_outbox_kan70 BEFORE INSERT ON outbox "
                        + "FOR EACH ROW EXECUTE FUNCTION reject_outbox_kan70()")
                .update();
        String response;
        try {
            response = send(token, body);
        } finally {
            jdbc.sql("DROP TRIGGER reject_outbox_kan70 ON outbox").update();
            jdbc.sql("DROP FUNCTION reject_outbox_kan70()").update();
        }

        assertThat(response).contains("DEPENDENCY_UNAVAILABLE").doesNotContain("storage unavailable");
        assertThat(status(memberId)).isEqualTo("ACTIVE");
    }

    private String send(String token, String body) throws Exception {
        MvcResult result = mvc.perform(post("/api/membership/member-management/graphql")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        if (result.getRequest().isAsyncStarted()) {
            result = mvc.perform(asyncDispatch(result)).andReturn();
        }
        return result.getResponse().getContentAsString();
    }
}

package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.application.service.UpdateMyContactDetailsService;
import com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** No personal data in events (KAN-2 P-05) and the read latency target (RNF-01-01). */
@AutoConfigureMockMvc
class PrivacyAndPerformanceIntegrationTest extends AcceptanceTestBase {
    private static final int WARM_UP = 100;
    private static final int REQUESTS = 400;

    @Autowired
    private UpdateMyContactDetailsService contactDetails;

    @Autowired
    private MockMvc mvc;

    @Test
    void putsNoPersonalDataInAnyEventOrStoredColumn() {
        String identity = identityNumber();
        UUID memberId = registration
                .register(new RegisterCandidateService.Command(
                        "Zyxel Privacy Holder",
                        identity,
                        "0987001122",
                        "private.holder@secret.ec",
                        "Hidden Avenue 99",
                        BondType.COMMON_EMPLOYER))
                .memberId();
        signals.bondCertified(Uuids.v7(), memberId);
        lifecycle.admit(memberId, certificateNumber(), LocalDate.of(2026, 1, 2));
        contactDetails.update(memberId, "0987003344", "new.private@secret.ec", "Hidden Avenue 100");
        lifecycle.suspend(memberId);
        lifecycle.exclude(memberId, new AssemblyMinutes("AG-9", LocalDate.of(2026, 1, 3)));

        List<String> published = jdbc.sql("SELECT payload FROM outbox WHERE event_key = ?")
                .param(memberId.toString())
                .query(String.class)
                .list();
        String stored = jdbc.sql("SELECT members::text FROM members WHERE member_id = ?")
                .param(memberId)
                .query(String.class)
                .single();

        assertThat(published).isNotEmpty();
        for (String secret : List.of("Zyxel", identity, "0987001122", "0987003344", "secret.ec", "Hidden Avenue")) {
            assertThat(published).noneMatch(payload -> payload.contains(secret));
            assertThat(stored).doesNotContain(secret);
        }
    }

    /**
     * Sequential requests of one client through security, GraphQL and the cache. It guards against
     * regressions; behaviour under load is measured with k6 in QA (ADR-103).
     */
    @Test
    void answersEligibilityWithinTheLatencyTarget() throws Exception {
        UUID memberId = activeMember();
        String token = accessToken(Uuids.v7(), "latency", List.of("TELLER"), null);
        String body = "{\"query\":\"{ eligibility(memberId: \\\"" + memberId + "\\\") { canTransact } }\"}";
        long[] nanos = new long[REQUESTS];

        for (int i = -WARM_UP; i < REQUESTS; i++) {
            long start = System.nanoTime();
            String response = send(token, body);
            if (i >= 0) {
                nanos[i] = System.nanoTime() - start;
            }
            assertThat(response).contains("canTransact");
        }
        Arrays.sort(nanos);
        long p95Millis = nanos[(int) (REQUESTS * 0.95)] / 1_000_000;

        assertThat(p95Millis).as("p95 of the eligibility query in ms").isLessThanOrEqualTo(100);
        java.nio.file.Files.writeString(
                java.nio.file.Path.of("build", "eligibility-p95.txt"), "p95_ms=" + p95Millis + "\n");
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

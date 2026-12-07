package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * Functional checks against a deployed service; skipped unless {@code QA_BASE_URL} is set.
 *
 * <pre>
 * QA_BASE_URL=https://<api-id>.execute-api.us-west-2.amazonaws.com QA_TELLER_TOKEN=... \
 *   ./gradlew :member-management-service:test --tests '*QaFunctionalTest'
 * </pre>
 */
@EnabledIfEnvironmentVariable(named = "QA_BASE_URL", matches = ".+")
class QaFunctionalTest {
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private static HttpResponse<String> query(String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create(System.getenv("QA_BASE_URL") + "/api/membership/member-management/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void rejectsARequestWithoutAToken() throws Exception {
        assertThat(query(null, "{\"query\":\"{ me { memberId } }\"}").statusCode())
                .isEqualTo(401);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "QA_TELLER_TOKEN", matches = ".+")
    void letsATellerListMembersButNotAsTheirOwnProfile() throws Exception {
        String token = System.getenv("QA_TELLER_TOKEN");

        assertThat(query(token, "{\"query\":\"{ members { totalCount } }\"}").body())
                .contains("totalCount")
                .doesNotContain("errors");
        assertThat(query(token, "{\"query\":\"{ me { memberId } }\"}").body()).contains("FORBIDDEN");
    }
}

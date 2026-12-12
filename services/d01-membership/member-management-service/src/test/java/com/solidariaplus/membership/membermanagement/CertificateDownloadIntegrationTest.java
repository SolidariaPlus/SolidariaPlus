package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.solidariaplus.membership.membermanagement.application.service.MemberLifecycleService;
import com.solidariaplus.membership.membermanagement.application.service.MembershipSignalService;
import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificateStoragePort;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Background generation, presigned download, permissions and access record (KAN-67, RF-01-12). */
class CertificateDownloadIntegrationTest extends IntegrationTestBase {
    private static final String DOWNLOAD =
            "query($id: UUID!) { certificateDownload(memberId: $id) { downloadUrl expiresAt } }";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired
    private RegisterCandidateService registration;

    @Autowired
    private MemberLifecycleService lifecycle;

    @Autowired
    private MembershipSignalService signals;

    @Autowired
    private ExecutionGraphQlService graphQl;

    @Autowired
    private CertificateStoragePort storage;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper mapper;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generatesTheCertificateAndDeliversItThroughAFiveMinuteLink() throws Exception {
        Registered member = activeMember("Mar\u00eda Pe\u00f1a");
        Instant before = Instant.now();

        Map<String, Object> link = download(member.id(), member.id(), "MEMBER");

        // Only what the contract publishes.
        assertThat(link).containsOnlyKeys("downloadUrl", "expiresAt");
        String url = (String) link.get("downloadUrl");
        assertThat(url)
                .contains("X-Amz-Expires=300", "X-Amz-Signature=")
                .doesNotContain("testsecretkey", "SecretAccessKey");
        assertThat(OffsetDateTime.parse((String) link.get("expiresAt")).toInstant())
                .isBetween(before.plusSeconds(299), Instant.now().plusSeconds(301));

        HttpResponse<byte[]> document = get(url);
        assertThat(document.statusCode()).isEqualTo(200);
        assertThat(document.headers().firstValue("Content-Disposition"))
                .hasValueSatisfying(
                        value -> assertThat(value).contains("certificate-" + member.certificate() + ".pdf"));
        try (PDDocument pdf = Loader.loadPDF(document.body())) {
            String content = new PDFTextStripper().getText(pdf);
            assertThat(content)
                    .contains("Certificado N.\u00ba " + member.certificate(), "Mar\u00eda Pe\u00f1a")
                    .contains("aportaciones acumuladas", "no constituyen capital social")
                    // RN-01-11: the holder is never presented as owner of capital.
                    .doesNotContainIgnoringCase("accionista")
                    .doesNotContainIgnoringCase("participaci\u00f3n en el capital");
        }
    }

    @Test
    void refusesDirectAccessToTheBucketAndExpiredLinks() throws Exception {
        Registered member = activeMember("Synthetic Person");
        String url = (String) download(member.id(), member.id(), "MEMBER").get("downloadUrl");
        String unsigned = url.substring(0, url.indexOf('?'));

        assertThat(get(unsigned).statusCode()).isEqualTo(403);
        assertThat(get(objectStoreUrl() + "/" + CERTIFICATES_BUCKET).statusCode())
                .isEqualTo(403);
        assertThat(get(url.replaceAll("X-Amz-Signature=\\w+", "X-Amz-Signature=0"))
                        .statusCode())
                .isEqualTo(403);

        String key = jdbc.sql("SELECT object_key FROM contribution_certificates WHERE member_id = ?")
                .param(member.id())
                .query(String.class)
                .single();
        String shortLived = storage.presignDownload(key, "c.pdf", Duration.ofSeconds(1));
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(get(shortLived).statusCode()).isEqualTo(403));
    }

    @Test
    void recordsEveryDeliveredAccessWithoutPersonalData() throws Exception {
        Registered member = activeMember("Private Name");

        download(member.id(), null, "TELLER");

        JsonNode event = accessRecords(member.id()).getFirst();
        assertThat(event.path("type").asString()).isEqualTo("ec.solidariaplus.compliance.AuditRecord.v1");
        assertThat(event.path("subject").asString()).isEqualTo(member.id().toString());
        JsonNode data = event.path("data");
        assertThat(data.path("recordType").asString()).isEqualTo("ACCESS");
        assertThat(data.path("action").asString()).isEqualTo("CERTIFICATE_DOWNLOADED");
        assertThat(data.path("actorRole").asString()).isEqualTo("TELLER");
        assertThat(data.path("outcome").asString()).isEqualTo("SUCCESS");
        assertThat(event.toString()).doesNotContain("Private Name", "X-Amz", "contribution-certificates");
        await().atMost(Duration.ofSeconds(30))
                .until(() ->
                        jdbc.sql("SELECT count(*) FROM outbox WHERE topic = 'audit.records' AND published_at IS NULL")
                                        .query(Long.class)
                                        .single()
                                == 0);
    }

    @Test
    void letsAuthorizedStaffAndTheOwnerOnly() {
        Registered member = activeMember("Synthetic Person");
        download(member.id(), null, "BOARD");

        assertThat(errors(member.id(), Uuids.v7(), "MEMBER")).containsExactly("FORBIDDEN");
        assertThat(errors(member.id(), null, "ACCOUNTANT")).containsExactly("FORBIDDEN");
        assertThat(errors(member.id(), null, "EXTERNAL_CONSULTANT")).containsExactly("FORBIDDEN");
        // Only the delivered access was recorded.
        assertThat(accessRecords(member.id())).hasSize(1);
    }

    @Test
    void deliversNothingForAMemberWhoIsNotActive() {
        Registered member = activeMember("Synthetic Person");
        lifecycle.suspend(member.id());

        assertThat(errors(member.id(), null, "TELLER")).containsExactly("MEMBER_NOT_ELIGIBLE");
        assertThat(errors(Uuids.v7(), null, "TELLER")).containsExactly("MEMBER_NOT_FOUND");
        assertThat(accessRecords(member.id())).isEmpty();
    }

    private record Registered(UUID id, int certificate) {}

    private Registered activeMember(String name) {
        UUID id = registration
                .register(new RegisterCandidateService.Command(
                        name,
                        SyntheticIdentity.next(),
                        "0990000000",
                        "synthetic@example.ec",
                        "Street 1",
                        BondType.FAMILY_GROUP))
                .memberId();
        signals.bondCertified(Uuids.v7(), id);
        int certificate = ThreadLocalRandom.current().nextInt(1_000_000, 2_000_000);
        lifecycle.admit(id, certificate, LocalDate.of(2026, 1, 2));
        await().atMost(Duration.ofSeconds(30))
                .until(() -> jdbc.sql("SELECT count(*) FROM contribution_certificates WHERE member_id = ?")
                                .param(id)
                                .query(Long.class)
                                .single()
                        == 1);
        return new Registered(id, certificate);
    }

    private GraphQlTester.Response execute(UUID memberId, UUID tokenMember, String role) {
        Jwt.Builder token = Jwt.withTokenValue("test")
                .header("alg", "ES256")
                .subject(Uuids.v7().toString())
                .claim("roles", List.of(role));
        if (tokenMember != null) {
            token.claim("mid", tokenMember.toString());
        }
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(token.build(), List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        return ExecutionGraphQlServiceTester.create(graphQl)
                .document(DOWNLOAD)
                .variable("id", memberId)
                .execute();
    }

    private Map<String, Object> download(UUID memberId, UUID tokenMember, String role) {
        Map<String, Object> link = new java.util.HashMap<>();
        execute(memberId, tokenMember, role)
                .path("certificateDownload")
                .entity(Map.class)
                .satisfies(value -> value.forEach((key, item) -> link.put(String.valueOf(key), item)));
        return link;
    }

    private List<String> errors(UUID memberId, UUID tokenMember, String role) {
        List<String> codes = new ArrayList<>();
        execute(memberId, tokenMember, role)
                .errors()
                .satisfy(errors -> errors.forEach(error ->
                        codes.add(String.valueOf(error.getExtensions().getOrDefault("code", error.getErrorType())))));
        return codes;
    }

    private List<JsonNode> accessRecords(UUID memberId) {
        return jdbc
                .sql("SELECT payload FROM outbox WHERE topic = 'audit.records' AND event_key = :key "
                        + "AND payload::jsonb -> 'data' ->> 'recordType' = 'ACCESS'")
                .param("key", memberId.toString())
                .query(String.class)
                .list()
                .stream()
                .map(mapper::readTree)
                .toList();
    }

    private static HttpResponse<byte[]> get(String url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}

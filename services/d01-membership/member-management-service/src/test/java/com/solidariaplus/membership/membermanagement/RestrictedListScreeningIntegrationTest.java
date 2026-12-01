package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.JsonNode;

/** Upload, background screening, matches on the restricted topic and retries (KAN-69, ADR-081). */
@ExtendWith(OutputCaptureExtension.class)
class RestrictedListScreeningIntegrationTest extends AcceptanceTestBase {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String HEADER = "entry_ref,identity_number,full_name\n";

    @Autowired
    private ExecutionGraphQlService graphQl;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    private record Person(UUID memberId, String identityNumber, String name) {}

    @Test
    void reportsMatchesByIdentityAndNameOnTheRestrictedTopicOnly(CapturedOutput logs) throws Exception {
        Person byNumber = register("Hermenegildo Quishpe " + word());
        Person byName = register("Wenceslao Borbor " + word());
        Person clean = register("Rosaura Tipantuna " + word());
        String reference = "L" + ThreadLocalRandom.current().nextInt(100_000);

        UUID listId = upload(HEADER
                + reference + "-A," + byNumber.identityNumber() + ",\n"
                + reference + "-B,," + byName.name().toUpperCase() + "\n");
        awaitStatus(listId, "SCREENED");

        assertThat(matches(listId))
                .containsExactlyInAnyOrder(
                        byNumber.memberId() + " IDENTITY_NUMBER", byName.memberId() + " NAME_SIMILARITY");
        List<ConsumerRecord<String, String>> restricted = consume(
                "member-management.screening",
                records -> records.stream()
                                .filter(record -> record.value().contains(listId.toString()))
                                .count()
                        == 2);
        for (ConsumerRecord<String, String> record : restricted) {
            JsonNode data = mapper.readTree(record.value()).path("data");
            assertThat(data.propertyNames())
                    .containsExactlyInAnyOrder(
                            "memberId", "screeningRunId", "listId", "listEntryRef", "matchType", "score", "detectedAt");
            assertThat(record.value()).doesNotContain(byNumber.identityNumber(), "Hermenegildo", "WENCESLAO");
        }
        assertThat(jdbc.sql("SELECT count(*) FROM outbox WHERE event_type = 'ScreeningMatchFound' "
                                + "AND topic <> 'member-management.screening'")
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(logs.getAll())
                .doesNotContain(byNumber.identityNumber(), byName.identityNumber(), clean.identityNumber())
                .doesNotContainIgnoringCase("Hermenegildo")
                .doesNotContainIgnoringCase("Wenceslao");
    }

    @Test
    void screensAMemberOnAdmissionAndReportsEachMatchOnce() throws Exception {
        String identity = SyntheticIdentity.next();
        UUID listId = upload(HEADER + "ADM-1," + identity + ",\n");
        awaitStatus(listId, "SCREENED");
        assertThat(matches(listId)).isEmpty();

        Person person = register("Anacleto Guaman " + word(), identity);
        signals.bondCertified(Uuids.v7(), person.memberId());
        lifecycle.admit(person.memberId(), certificateNumber(), LocalDate.of(2026, 1, 2));

        await().atMost(PATIENCE)
                .untilAsserted(
                        () -> assertThat(matches(listId)).containsExactly(person.memberId() + " IDENTITY_NUMBER"));

        // The list is processed again, as after an interrupted run.
        jdbc.sql("UPDATE restricted_lists SET status = 'SCREENING' WHERE list_id = ?")
                .param(listId)
                .update();
        awaitStatus(listId, "SCREENED");
        assertThat(events(listId)).isEqualTo(1);
    }

    @Test
    void retriesAFailedRunUntilItSucceeds() throws Exception {
        Person person = register("Eustaquio Chimborazo " + word());
        String trigger = "reject_matches_" + ThreadLocalRandom.current().nextInt(1_000_000);
        jdbc.sql("CREATE FUNCTION " + trigger + "() RETURNS trigger LANGUAGE plpgsql AS "
                        + "$$ BEGIN RAISE EXCEPTION 'unavailable'; END $$")
                .update();
        jdbc.sql("CREATE TRIGGER " + trigger + " BEFORE INSERT ON screening_matches FOR EACH ROW EXECUTE FUNCTION "
                        + trigger + "()")
                .update();
        UUID listId;
        try {
            listId = upload(HEADER + "RET-1," + person.identityNumber() + ",\n");
            awaitStatus(listId, "SCREENING");
            assertThat(events(listId)).isZero();
        } finally {
            jdbc.sql("DROP TRIGGER " + trigger + " ON screening_matches").update();
            jdbc.sql("DROP FUNCTION " + trigger + "()").update();
        }

        awaitStatus(listId, "SCREENED");
        assertThat(events(listId)).isEqualTo(1);
    }

    @Test
    void rejectsAnInvalidFileAndExpiresAnUploadThatNeverArrives() throws Exception {
        UUID invalid = upload("name;number\nAna;1\n");
        awaitStatus(invalid, "REJECTED");
        assertThat(jdbc.sql("SELECT status_detail FROM restricted_lists WHERE list_id = ?")
                        .param(invalid)
                        .query(String.class)
                        .single())
                .isEqualTo("HEADER");

        UUID never = request("never.csv").listId();
        jdbc.sql("UPDATE restricted_lists SET upload_expires_at = now() - interval '1 hour' WHERE list_id = ?")
                .param(never)
                .update();
        awaitStatus(never, "EXPIRED");
    }

    @Test
    void refusesToReadTheBucketWithoutASignature() throws Exception {
        Upload upload = request("private.csv");
        assertThat(put(upload.url(), HEADER + "P-1,,Nobody\n").statusCode()).isEqualTo(200);
        String unsigned = upload.url().substring(0, upload.url().indexOf('?'));

        assertThat(HTTP.send(
                                HttpRequest.newBuilder(URI.create(unsigned)).build(),
                                HttpResponse.BodyHandlers.discarding())
                        .statusCode())
                .isEqualTo(403);
        assertThat(upload.url()).contains("X-Amz-Expires=300");
    }

    private record Upload(UUID listId, String url) {}

    /** As the Compliance delegate does it: a presigned URL, then the file goes straight to S3. */
    private Upload request(String filename) {
        Jwt token = Jwt.withTokenValue("test")
                .header("alg", "ES256")
                .subject(Uuids.v7().toString())
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(
                        token,
                        List.of(
                                new SimpleGrantedAuthority("ROLE_BOARD"),
                                new SimpleGrantedAuthority("FN_COMPLIANCE"))));
        Map<?, ?> result = ExecutionGraphQlServiceTester.create(graphQl)
                .document("mutation($name: String!) { requestRestrictedListUpload("
                        + "filename: $name, contentType: \"text/csv\") { listId presignedUrl } }")
                .variable("name", filename)
                .execute()
                .path("requestRestrictedListUpload")
                .entity(Map.class)
                .get();
        return new Upload(UUID.fromString((String) result.get("listId")), (String) result.get("presignedUrl"));
    }

    private UUID upload(String csv) throws Exception {
        Upload upload = request("list.csv");
        assertThat(put(upload.url(), csv).statusCode()).isEqualTo(200);
        return upload.listId();
    }

    private static HttpResponse<String> put(String url, String csv) throws Exception {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "text/csv")
                        .PUT(HttpRequest.BodyPublishers.ofString(csv))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private Person register(String name) {
        return register(name, SyntheticIdentity.next());
    }

    private Person register(String name, String identityNumber) {
        UUID memberId = registration
                .register(
                        new com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService
                                .Command(
                                name,
                                identityNumber,
                                "0990000000",
                                "synthetic@example.ec",
                                "Street 1",
                                BondType.FAMILY_GROUP))
                .memberId();
        return new Person(memberId, identityNumber, name);
    }

    /** Letters only, so that people of different tests do not resemble each other. */
    private static String word() {
        return ThreadLocalRandom.current()
                .ints(10, 'a', 'z' + 1)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
    }

    private void awaitStatus(UUID listId, String status) {
        await().atMost(PATIENCE)
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> assertThat(jdbc.sql("SELECT status FROM restricted_lists WHERE list_id = ?")
                                .param(listId)
                                .query(String.class)
                                .single())
                        .isEqualTo(status));
    }

    private List<String> matches(UUID listId) {
        return jdbc.sql("SELECT member_id || ' ' || match_type FROM screening_matches WHERE list_id = ?")
                .param(listId)
                .query(String.class)
                .list();
    }

    private long events(UUID listId) {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE event_type = 'ScreeningMatchFound' AND payload LIKE ?")
                .param("%" + listId + "%")
                .query(Long.class)
                .single();
    }
}

package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidariaplus.membership.membermanagement.application.service.MembershipSignalService;
import com.solidariaplus.membership.membermanagement.domain.model.Restriction;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import graphql.schema.FieldCoordinates;
import graphql.schema.GraphQLObjectType;
import graphql.schema.GraphQLSchema;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ExecutionGraphQlService;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.execution.GraphQlSource;
import org.springframework.graphql.test.tester.ExecutionGraphQlServiceTester;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Operations of the contract with allowed and denied roles, invalid fields and domain errors. */
class GraphQlApiIntegrationTest extends IntegrationTestBase {
    private static final AtomicInteger CERTIFICATES = new AtomicInteger(1000);

    private static final String REGISTER = """
            mutation($input: RegisterCandidateInput!) {
              registerCandidate(input: $input) { memberId memberNumber bondType registeredAt }
            }""";
    private static final String ADMIT = """
            mutation($input: AdmitMemberInput!) {
              admitMember(input: $input) { memberId memberNumber certificateNumber admissionDate admittedAt }
            }""";
    private static final String MEMBER = """
            query($id: UUID!) {
              member(memberId: $id) {
                memberId memberNumber bondType status admissionDate certificateNumber registeredAt
                eligibility { version canTransact canApplyForCredit canVote restrictions effectiveAt }
              }
            }""";
    private static final String MEMBERS = """
            query($filter: MemberFilter, $page: PaginationInput) {
              members(filter: $filter, pagination: $page) {
                totalCount
                edges { cursor node { memberId } }
                pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
              }
            }""";

    @Autowired
    private ExecutionGraphQlService graphQlService;

    @Autowired
    private GraphQlSource graphQlSource;

    @Autowired
    private MembershipSignalService signals;

    @Autowired
    private JdbcClient jdbc;

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publishesEveryOperationOfTheContractWithAResolver() {
        GraphQLSchema schema = graphQlSource.schema();

        assertThat(operations(schema, schema.getQueryType()))
                .containsExactlyInAnyOrder("me", "eligibility", "member", "members", "certificateDownload");
        assertThat(operations(schema, schema.getMutationType()))
                .containsExactlyInAnyOrder(
                        "registerCandidate",
                        "admitMember",
                        "rejectCandidate",
                        "suspendMember",
                        "reinstateMember",
                        "excludeMember",
                        "updateMyContactDetails",
                        "requestRestrictedListUpload",
                        "requestWithdrawal",
                        "authorizeWithdrawal");
    }

    private static List<String> operations(GraphQLSchema schema, GraphQLObjectType type) {
        return type.getFieldDefinitions().stream()
                .map(field -> field.getName())
                .filter(name ->
                        schema.getCodeRegistry().hasDataFetcher(FieldCoordinates.coordinates(type.getName(), name)))
                .toList();
    }

    @Test
    void enforcesThePermissionOfEveryOperation() {
        UUID id = Uuids.v7();
        String uuid = "\"" + id + "\"";
        Map<String, List<String>> allowed = new LinkedHashMap<>();
        allowed.put("{ me { memberId } }", List.of("MEMBER"));
        allowed.put("{ eligibility(memberId: " + uuid + ") { version } }", List.of("TELLER", "BOARD"));
        allowed.put("{ certificateDownload(memberId: " + uuid + ") { downloadUrl } }", List.of("TELLER", "BOARD"));
        allowed.put("{ member(memberId: " + uuid + ") { memberId } }", List.of("TELLER", "BOARD", "ACCOUNTANT"));
        allowed.put("{ members { totalCount } }", List.of("TELLER", "BOARD"));
        allowed.put(
                "mutation { registerCandidate(input: {fullName: \"A\", identityNumber: \"1\", "
                        + "birthDate: \"1990-01-01\", phone: \"1\", email: \"a@b.ec\", address: \"x\", "
                        + "bondType: FAMILY_GROUP, bondEvidenceDescription: \"x\"}) { memberId } }",
                List.of("TELLER"));
        allowed.put(
                "mutation { admitMember(input: {memberId: " + uuid
                        + ", certificateNumber: 1, admissionDate: \"2026-01-01\"}) { memberId } }",
                List.of("BOARD"));
        allowed.put("mutation { rejectCandidate(memberId: " + uuid + ", reason: \"r\") }", List.of("BOARD"));
        allowed.put("mutation { suspendMember(memberId: " + uuid + ") { memberId } }", List.of("BOARD"));
        allowed.put("mutation { reinstateMember(memberId: " + uuid + ") { memberId } }", List.of("BOARD"));
        allowed.put(
                "mutation { excludeMember(input: {memberId: " + uuid
                        + ", assemblyMinutes: {number: \"1\", date: \"2026-01-01\"}}) { memberId } }",
                List.of("BOARD"));
        allowed.put("mutation { updateMyContactDetails(input: {phone: \"099\"}) { memberId } }", List.of("MEMBER"));
        allowed.put(
                "mutation { requestRestrictedListUpload(filename: \"l.csv\", contentType: \"text/csv\") "
                        + "{ listId } }",
                List.of());

        allowed.put(
                "mutation { requestWithdrawal(input: {memberId: " + uuid
                        + ", positionCents: 1, obligationsCents: 0}) { settlementId } }",
                List.of("BOARD"));
        allowed.put("mutation { authorizeWithdrawal(settlementId: " + uuid + ") { settlementId } }", List.of("BOARD"));

        allowed.forEach((document, roles) -> {
            for (String role : List.of("MEMBER", "TELLER", "BOARD", "ACCOUNTANT", "EXTERNAL_CONSULTANT")) {
                List<String> codes = codes(as(Uuids.v7(), "ROLE_" + role).document(document));
                if (roles.contains(role)) {
                    assertThat(codes).as("%s: %s", role, document).doesNotContain("FORBIDDEN");
                } else {
                    assertThat(codes).as("%s: %s", role, document).containsExactly("FORBIDDEN");
                }
            }
        });
    }

    @Test
    void reservesTheRestrictedListUploadToTheComplianceDelegate() {
        as(null, "ROLE_BOARD", "FN_COMPLIANCE")
                .document("mutation { requestRestrictedListUpload(filename: \"l.csv\", contentType: \"text/csv\") "
                        + "{ presignedUrl listId expiresAt } }")
                .execute()
                .path("requestRestrictedListUpload.presignedUrl")
                .entity(String.class)
                .satisfies(url -> assertThat(url).contains("restricted-lists/"));
    }

    @Test
    void registersAdmitsAndFollowsTheLifecycle() {
        String identity = identityNumber();
        UUID memberId = register(identity);

        assertThat(codes(admit(memberId))).containsExactly("BOND_NOT_CERTIFIED");

        signals.bondCertified(Uuids.v7(), memberId);
        admit(memberId).execute().path("admitMember.certificateNumber").hasValue();

        as(null, "ROLE_ACCOUNTANT")
                .document(MEMBER)
                .variable("id", memberId)
                .execute()
                .path("member.status")
                .entity(String.class)
                .isEqualTo("ACTIVE")
                .path("member.eligibility.version")
                .entity(Integer.class)
                .isEqualTo(2);

        GraphQlTester board = as(null, "ROLE_BOARD");
        board.document("mutation($id: UUID!) { suspendMember(memberId: $id) { memberId suspendedAt } }")
                .variable("id", memberId)
                .execute()
                .path("suspendMember.suspendedAt")
                .hasValue();
        as(memberId, "ROLE_MEMBER")
                .document("{ me { status eligibility { restrictions } } }")
                .execute()
                .path("me.eligibility.restrictions")
                .entityList(String.class)
                .containsExactly("SUSPENDED");

        as(null, "ROLE_BOARD")
                .document("mutation($id: UUID!) { reinstateMember(memberId: $id) { status } }")
                .variable("id", memberId)
                .execute()
                .path("reinstateMember.status")
                .entity(String.class)
                .isEqualTo("ACTIVE");

        as(null, "ROLE_BOARD")
                .document("""
                        mutation($input: ExcludeMemberInput!) {
                          excludeMember(input: $input) {
                            memberId endType assemblyMinutes { number date } endedAt
                          }
                        }""")
                .variable(
                        "input",
                        Map.of("memberId", memberId, "assemblyMinutes", Map.of("number", "AG-1", "date", "2026-01-02")))
                .execute()
                .path("excludeMember.endType")
                .entity(String.class)
                .isEqualTo("EXCLUDED");

        assertThat(jdbc.sql("SELECT status FROM member_status_changes WHERE member_id = ? ORDER BY change_number")
                        .param(memberId)
                        .query(String.class)
                        .list())
                .containsExactly("PENDING", "ACTIVE", "SUSPENDED", "ACTIVE", "EXCLUDED");
        // Personal data is stored as ciphertext only.
        assertThat(jdbc.sql("SELECT identity_number_enc FROM members WHERE member_id = ?")
                        .param(memberId)
                        .query(String.class)
                        .single())
                .doesNotContain(identity);
    }

    @Test
    void rejectsACandidateAndAppliesReportedRestrictions() {
        UUID rejected = register(identityNumber());
        as(null, "ROLE_BOARD")
                .document("mutation($id: UUID!) { rejectCandidate(memberId: $id, reason: \"No bond\") }")
                .variable("id", rejected)
                .execute()
                .path("rejectCandidate")
                .entity(Boolean.class)
                .isEqualTo(true);

        UUID memberId = register(identityNumber());
        UUID eventId = Uuids.v7();
        signals.restrictionReported(eventId, memberId, Restriction.CREDIT_DELINQUENCY);
        signals.restrictionReported(eventId, memberId, Restriction.CREDIT_DELINQUENCY);

        as(memberId, "ROLE_MEMBER")
                .document("query($id: UUID!) { eligibility(memberId: $id) { version restrictions } }")
                .variable("id", memberId)
                .execute()
                .path("eligibility.version")
                .entity(Integer.class)
                .isEqualTo(2)
                .path("eligibility.restrictions")
                .entityList(String.class)
                .containsExactly("PENDING", "CREDIT_DELINQUENCY");
    }

    @Test
    void letsAMemberReadOnlyTheirOwnEligibility() {
        UUID memberId = register(identityNumber());

        assertThat(codes(as(Uuids.v7(), "ROLE_MEMBER")
                        .document("query($id: UUID!) { eligibility(memberId: $id) { version } }")
                        .variable("id", memberId)))
                .containsExactly("FORBIDDEN");
    }

    @Test
    void updatesTheContactDetailsOfTheSignedInMember() {
        UUID memberId = register(identityNumber());

        as(memberId, "ROLE_MEMBER")
                .document("mutation { updateMyContactDetails(input: {phone: \"0991112222\"}) { memberId } }")
                .execute()
                .path("updateMyContactDetails.memberId")
                .entity(UUID.class)
                .isEqualTo(memberId);

        assertThat(jdbc.sql("SELECT count(*) FROM contact_changes WHERE member_id = ?")
                        .param(memberId)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(codes(as(memberId, "ROLE_MEMBER")
                        .document("mutation { updateMyContactDetails(input: {}) { memberId } }")))
                .containsExactly("VALIDATION_FAILED");
        assertThat(codes(as(memberId, "ROLE_MEMBER")
                        .document("mutation { updateMyContactDetails(input: {email: \"nope\"}) { memberId } }")))
                .containsExactly("VALIDATION_FAILED");
    }

    @Test
    void reportsInvalidFieldsAndDomainErrorsWithoutPersonalData() {
        String identity = identityNumber();
        register(identity);

        assertError(registration(identity), "IDENTITY_NUMBER_ALREADY_REGISTERED", identity);
        assertError(registration("12AB"), "IDENTITY_NUMBER_INVALID", "12AB");

        Map<String, Object> input = registrationInput(identityNumber());
        input.put("email", "not-an-email");
        assertError(
                as(null, "ROLE_TELLER").document(REGISTER).variable("input", input),
                "VALIDATION_FAILED",
                "not-an-email");

        assertThat(codes(as(null, "ROLE_BOARD")
                        .document("mutation($id: UUID!) { suspendMember(memberId: $id) { memberId } }")
                        .variable("id", Uuids.v7())))
                .containsExactly("MEMBER_NOT_FOUND");
        UUID pending = register(identityNumber());
        assertThat(codes(as(null, "ROLE_BOARD")
                        .document("mutation($id: UUID!) { suspendMember(memberId: $id) { memberId } }")
                        .variable("id", pending)))
                .containsExactly("MEMBER_NOT_ELIGIBLE");
        assertThat(codes(as(null, "ROLE_BOARD")
                        .document("mutation { excludeMember(input: {memberId: \"" + Uuids.v7()
                                + "\", assemblyMinutes: {number: \" \", date: \"2026-01-02\"}}) { memberId } }")))
                .containsExactly("ASSEMBLY_MINUTES_REQUIRED");
    }

    @Test
    void filtersAndPaginatesMembers() {
        List<UUID> registered = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            registered.add(register(identityNumber(), "NEIGHBOURHOOD"));
        }
        Map<String, Object> filter = Map.of("bondType", "NEIGHBOURHOOD", "status", "PENDING");

        GraphQlTester.Response first = members(filter, Map.of("first", 2));
        first.path("members.totalCount").entity(Integer.class).isEqualTo(3);
        first.path("members.pageInfo.hasNextPage").entity(Boolean.class).isEqualTo(true);
        first.path("members.edges[*].node.memberId")
                .entityList(UUID.class)
                .containsExactly(registered.get(0), registered.get(1));
        String cursor =
                first.path("members.pageInfo.endCursor").entity(String.class).get();

        GraphQlTester.Response next = members(filter, Map.of("first", 2, "after", cursor));
        next.path("members.edges[*].node.memberId").entityList(UUID.class).containsExactly(registered.get(2));
        next.path("members.pageInfo.hasPreviousPage").entity(Boolean.class).isEqualTo(true);

        members(filter, Map.of("last", 1))
                .path("members.edges[*].node.memberId")
                .entityList(UUID.class)
                .containsExactly(registered.get(2));
        members(Map.of("registeredTo", "2000-01-01"), Map.of())
                .path("members.totalCount")
                .entity(Integer.class)
                .isEqualTo(0);
        assertThat(codes(as(null, "ROLE_TELLER").document(MEMBERS).variable("page", Map.of("first", 500))))
                .containsExactly("VALIDATION_FAILED");
    }

    private GraphQlTester.Response members(Map<String, Object> filter, Map<String, Object> page) {
        return as(null, "ROLE_TELLER")
                .document(MEMBERS)
                .variable("filter", filter)
                .variable("page", page)
                .execute();
    }

    /** Signs in with the claims of an MS-17 token and returns a tester for that user. */
    private GraphQlTester as(UUID memberId, String... authorities) {
        Jwt.Builder token = Jwt.withTokenValue("test")
                .header("alg", "ES256")
                .subject(Uuids.v7().toString());
        if (memberId != null) {
            token.claim("mid", memberId.toString());
        }
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(
                        token.build(),
                        Arrays.stream(authorities)
                                .map(SimpleGrantedAuthority::new)
                                .toList()));
        return ExecutionGraphQlServiceTester.create(graphQlService);
    }

    private static List<String> codes(GraphQlTester.Request<?> request) {
        List<String> codes = new ArrayList<>();
        request.execute().errors().satisfy(errors -> errors.forEach(error -> codes.add(code(error))));
        return codes;
    }

    private static String code(ResponseError error) {
        return String.valueOf(error.getExtensions().getOrDefault("code", error.getErrorType()));
    }

    private static void assertError(GraphQlTester.Request<?> request, String code, String secret) {
        request.execute().errors().satisfy(errors -> {
            assertThat(errors).extracting(GraphQlApiIntegrationTest::code).containsExactly(code);
            assertThat(errors.getFirst().getMessage()).doesNotContain(secret);
        });
    }

    private static String identityNumber() {
        return SyntheticIdentity.next();
    }

    private static Map<String, Object> registrationInput(String identityNumber) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("fullName", "Synthetic Person");
        input.put("identityNumber", identityNumber);
        input.put("birthDate", "1990-05-20");
        input.put("phone", "0990000000");
        input.put("email", "synthetic@example.ec");
        input.put("address", "Synthetic street 1");
        input.put("bondType", "FAMILY_GROUP");
        input.put("bondEvidenceDescription", "Synthetic evidence");
        return input;
    }

    private GraphQlTester.Request<?> registration(String identityNumber) {
        return as(null, "ROLE_TELLER").document(REGISTER).variable("input", registrationInput(identityNumber));
    }

    private UUID register(String identityNumber) {
        return register(identityNumber, "FAMILY_GROUP");
    }

    private UUID register(String identityNumber, String bondType) {
        Map<String, Object> input = registrationInput(identityNumber);
        input.put("bondType", bondType);
        return as(null, "ROLE_TELLER")
                .document(REGISTER)
                .variable("input", input)
                .execute()
                .path("registerCandidate.memberId")
                .entity(UUID.class)
                .get();
    }

    private GraphQlTester.Request<?> admit(UUID memberId) {
        return as(null, "ROLE_BOARD")
                .document(ADMIT)
                .variable(
                        "input",
                        Map.of(
                                "memberId",
                                memberId,
                                "certificateNumber",
                                CERTIFICATES.incrementAndGet(),
                                "admissionDate",
                                "2026-01-02"));
    }
}

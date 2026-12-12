package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.solidariaplus.membership.membermanagement.application.service.MemberLifecycleService;
import com.solidariaplus.membership.membermanagement.application.service.RegisterCandidateService;
import com.solidariaplus.membership.membermanagement.domain.model.BondType;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Contract with MS-17 (tokens, SessionRevoked, MemberAdmitted) and with MS-02 (BondCertified). */
@AutoConfigureMockMvc
class IdentityIntegrationTest extends IntegrationTestBase {
    private static final String ENDPOINT = "/api/membership/member-management/graphql";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private JsonMapper mapper;

    @Autowired
    private RegisterCandidateService registration;

    @Autowired
    private MemberLifecycleService lifecycle;

    @Test
    void requiresAnAccessTokenExceptForHealth() throws Exception {
        assertThat(mvc.perform(post(ENDPOINT)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                        .andReturn()
                        .getResponse()
                        .getStatus())
                .isEqualTo(401);
        assertThat(mvc.perform(get("/actuator/health/liveness"))
                        .andReturn()
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
    }

    @Test
    void servesTheMemberOfTheTokenUntilTheSessionIsRevoked() throws Exception {
        Member member = register(SyntheticIdentity.next());
        UUID subject = Uuids.v7();
        String sessionId = UUID.randomUUID().toString();
        String token = accessToken(subject, sessionId, List.of("MEMBER"), member.memberId());

        assertThat(me(token)).isEqualTo("{\"data\":{\"me\":{\"memberNumber\":\"" + member.memberNumber() + "\"}}}");

        publish(
                "identity-access.events",
                "ec.solidariaplus.identity.SessionRevoked.v1",
                Map.of(
                        "subject",
                        subject,
                        "sessionId",
                        sessionId,
                        "scope",
                        "SESSION",
                        "revokedAt",
                        Instant.now(),
                        "tokensExpireBy",
                        Instant.now().plusSeconds(600)));

        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(status(token)).isEqualTo(401));
    }

    @Test
    void admitsAfterBondCertifiedAndPublishesTheEventThatMs17Reads() {
        Member member = register(SyntheticIdentity.next());
        publishBondCertified(member.memberId());
        await().atMost(Duration.ofSeconds(30))
                .ignoreExceptions()
                .untilAsserted(() -> lifecycle.admit(member.memberId(), 1, LocalDate.parse("2026-01-02")));

        JsonNode admitted = readEvent("ec.solidariaplus.membership.MemberAdmitted.v1", member.memberId());

        assertThat(admitted.path("specversion").asString()).isEqualTo("1.0");
        assertThat(UUID.fromString(admitted.path("id").asString()).version()).isEqualTo(7);
        assertThat(admitted.path("subject").asString())
                .isEqualTo(member.memberId().toString());
        assertThat(admitted.path("data").isObject()).isTrue();
        assertThat(admitted.path("data").path("memberNumber").asString()).isEqualTo(member.memberNumber());
        assertThat(admitted.path("data").path("admissionDate").asString()).isEqualTo("2026-01-02");
    }

    private Member register(String identityNumber) {
        return registration.register(new RegisterCandidateService.Command(
                "Synthetic Person",
                identityNumber,
                "0990000000",
                "synthetic@example.ec",
                "Street 1",
                BondType.COMMON_EMPLOYER));
    }

    private void publishBondCertified(UUID memberId) {
        Map<String, Object> data = Map.of(
                "memberId",
                memberId,
                "kycFileId",
                Uuids.v7(),
                "bondType",
                BondType.COMMON_EMPLOYER,
                "decidedAt",
                Instant.now());
        kafka.send(
                        "smart-kyc-onboarding.events",
                        mapper.writeValueAsString(Map.of(
                                "specversion", "1.0",
                                "id", Uuids.v7(),
                                "source", "/services/smart-kyc-onboarding-service",
                                "type", "ec.solidariaplus.membership.BondCertified.v1",
                                "data", data)))
                .join();
    }

    private void publish(String topic, String type, Map<String, Object> data) {
        kafka.send(topic, mapper.writeValueAsString(Map.of("id", Uuids.v7(), "type", type, "data", data)))
                .join();
    }

    private String me(String token) throws Exception {
        MvcResult result = mvc.perform(query(token)).andReturn();
        if (result.getRequest().isAsyncStarted()) {
            result = mvc.perform(asyncDispatch(result)).andReturn();
        }
        return result.getResponse().getContentAsString();
    }

    private int status(String token) throws Exception {
        return mvc.perform(query(token)).andReturn().getResponse().getStatus();
    }

    private static org.springframework.test.web.servlet.RequestBuilder query(String token) {
        return post(ENDPOINT)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\":\"{ me { memberNumber } }\"}");
    }

    private JsonNode readEvent(String type, UUID memberId) {
        Map<String, Object> settings = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest");
        List<JsonNode> found = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(settings, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("member-management.events"));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    JsonNode event = mapper.readTree(record.value());
                    if (type.equals(event.path("type").asString())
                            && memberId.toString().equals(record.key())) {
                        found.add(event);
                    }
                });
                return !found.isEmpty();
            });
        }
        return found.getFirst();
    }
}

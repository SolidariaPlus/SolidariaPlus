package com.solidariaplus.membership.membermanagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import com.solidariaplus.membership.membermanagement.application.event.EligibilityHeartbeatPublisher;
import com.solidariaplus.membership.membermanagement.application.service.CertificateDownloadService;
import com.solidariaplus.membership.membermanagement.domain.model.Actor;
import com.solidariaplus.membership.membermanagement.domain.model.Member;
import com.solidariaplus.membership.membermanagement.domain.model.Uuids;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Producers and consumers against contracts/asyncapi (ADR-050): what MS-01 puts on Kafka is
 * validated with the schemas, and what it consumes is driven by the examples of the contract.
 */
@Tag("contract")
class AsyncApiContractIntegrationTest extends AcceptanceTestBase {
    private static final Path CONTRACTS = Path.of(System.getProperty("contracts.dir", "../../../contracts"));

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private EligibilityHeartbeatPublisher heartbeat;

    @Autowired
    private CertificateDownloadService certificates;

    @Test
    void publishesEveryEventAsTheContractDefinesIt() throws IOException {
        UUID admitted = activeMember();
        lifecycle.suspend(admitted);
        lifecycle.reinstate(admitted);
        await().atMost(PATIENCE)
                .until(() -> jdbc.sql("SELECT count(*) FROM contribution_certificates WHERE member_id = ?")
                                .param(admitted)
                                .query(Long.class)
                                .single()
                        == 1);
        certificates.download(admitted, new Actor(Uuids.v7().toString(), "TELLER"));
        lifecycle.exclude(
                admitted,
                new com.solidariaplus.membership.membermanagement.domain.model.AssemblyMinutes(
                        "AG-1", LocalDate.of(2026, 1, 3)));
        heartbeat.publishHeartbeat();

        Set<String> expected = Set.of(
                "MemberRegistered",
                "MemberAdmitted",
                "MemberSuspended",
                "MembershipEnded",
                "EligibilityChanged",
                "EligibilityHeartbeat");
        List<ConsumerRecord<String, String>> events = consume(
                "member-management.events",
                records -> names(records).containsAll(expected)
                        && records.stream()
                                .anyMatch(r -> r.value().contains("MembershipEnded")
                                        && r.key().equals(admitted.toString())));
        List<ConsumerRecord<String, String>> audit = consume(
                "audit.records",
                records -> records.stream().anyMatch(r -> r.key().equals(admitted.toString())));

        YamlContract contract = YamlContract.load("asyncapi/member-management.asyncapi.yaml");
        for (ConsumerRecord<String, String> record : events) {
            String name = name(record.value());
            assertThat(contract.violations(name + "Event", record.value()))
                    .as("%s: %s", name, record.value())
                    .isEmpty();
            assertThat(record.key())
                    .isEqualTo(contract.tree(record.value()).path("subject").asText());
        }
        for (ConsumerRecord<String, String> record : audit) {
            assertThat(contract.violations("AuditRecordEvent", record.value()))
                    .as(record.value())
                    .isEmpty();
        }
        // ScreeningMatchFound is validated by RestrictedListScreeningIntegrationTest.
        assertThat(contract.sentMessages())
                .containsExactlyInAnyOrder(
                        "MemberRegistered",
                        "MemberAdmitted",
                        "MemberSuspended",
                        "MembershipEnded",
                        "EligibilityChanged",
                        "EligibilityHeartbeat",
                        "ScreeningMatchFound",
                        "AuditRecord");
    }

    @Test
    void consumesTheExamplesOfTheContract() throws IOException {
        YamlContract contract = YamlContract.load("asyncapi/member-management.asyncapi.yaml");
        Member rejected = candidate();
        Member certified = candidate();

        publish(contract, "smart-kyc-onboarding.events", "BondRejected", rejected.memberId(), Uuids.v7());
        publish(contract, "smart-kyc-onboarding.events", "BondCertified", certified.memberId(), Uuids.v7());
        await().atMost(PATIENCE)
                .untilAsserted(() -> assertThat(status(rejected.memberId())).isEqualTo("WITHDRAWN"));
        await().atMost(PATIENCE)
                .ignoreExceptions()
                .untilAsserted(
                        () -> lifecycle.admit(certified.memberId(), certificateNumber(), LocalDate.of(2026, 1, 2)));

        UUID member = certified.memberId();
        UUID notice = Uuids.v7();
        publish(contract, "interest-and-contributions.events", "MemberInArrears", member, notice);
        // Delivered twice, applied once.
        publish(contract, "interest-and-contributions.events", "MemberInArrears", member, notice);
        publish(contract, "portfolio-recovery.events", "MemberDelinquent", member, Uuids.v7());
        awaitRestrictions(member, "CONTRIBUTION_ARREARS", "CREDIT_DELINQUENCY");

        publish(contract, "interest-and-contributions.events", "ArrearsCleared", member, Uuids.v7());
        publish(contract, "portfolio-recovery.events", "DelinquencyCleared", member, Uuids.v7());
        awaitRestrictions(member);
        // Admission plus two restrictions and their two removals: versions 2 to 6.
        assertThat(jdbc.sql("SELECT version FROM eligibility WHERE member_id = ?")
                        .param(member)
                        .query(Integer.class)
                        .single())
                .isEqualTo(6);
    }

    @Test
    void consumesSessionRevokedAsMs17DefinesIt() throws IOException {
        YamlContract identity = YamlContract.load("asyncapi/identity-access.asyncapi.yaml");

        assertThat(identity.violations("SessionRevokedEvent", identity.example("SessionRevoked")))
                .isEmpty();
    }

    @Test
    void hasExamplesThatMatchTheirOwnSchemas() throws IOException {
        for (String file :
                List.of("asyncapi/member-management.asyncapi.yaml", "asyncapi/identity-access.asyncapi.yaml")) {
            YamlContract contract = YamlContract.load(file);
            for (var message :
                    contract.document().path("components").path("messages").properties()) {
                String schema = message.getValue().path("payload").path("$ref").asText();
                schema = schema.substring(schema.lastIndexOf('/') + 1);
                for (var example : message.getValue().path("examples")) {
                    assertThat(contract.violations(
                                    schema, example.path("payload").toString()))
                            .as("%s: %s", file, message.getKey())
                            .isEmpty();
                }
            }
        }
    }

    private void awaitRestrictions(UUID member, String... restrictions) {
        await().atMost(PATIENCE)
                .untilAsserted(() -> assertThat(
                                jdbc.sql("SELECT restriction FROM eligibility_restrictions WHERE member_id = ?")
                                        .param(member)
                                        .query(String.class)
                                        .list())
                        .containsExactlyInAnyOrder(restrictions));
    }

    /** The contract example, for the given member and event id. */
    private void publish(YamlContract contract, String topic, String name, UUID memberId, UUID eventId)
            throws IOException {
        var event = (com.fasterxml.jackson.databind.node.ObjectNode) contract.tree(contract.example(name));
        event.put("id", eventId.toString());
        event.put("subject", memberId.toString());
        ((com.fasterxml.jackson.databind.node.ObjectNode) event.get("data")).put("memberId", memberId.toString());
        assertThat(contract.violations(name + "Event", event.toString()))
                .as(name)
                .isEmpty();
        kafka.send(topic, memberId.toString(), event.toString()).join();
    }

    private String name(String payload) {
        String type = mapper.readTree(payload).path("type").asString();
        String[] parts = type.split("\\.");
        return parts[parts.length - 2];
    }

    private Set<String> names(List<ConsumerRecord<String, String>> records) {
        Set<String> names = new HashSet<>();
        records.forEach(record -> names.add(name(record.value())));
        return names;
    }

    /** The schemas of one AsyncAPI document; they are JSON Schema. */
    private record YamlContract(com.fasterxml.jackson.databind.JsonNode document) {
        private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
                new com.fasterxml.jackson.databind.ObjectMapper();

        static YamlContract load(String file) throws IOException {
            return new YamlContract(
                    new YAMLMapper().readTree(CONTRACTS.resolve(file).toFile()));
        }

        com.fasterxml.jackson.databind.JsonNode tree(String json) throws IOException {
            return JSON.readTree(json);
        }

        Set<ValidationMessage> violations(String schemaName, String payload) throws IOException {
            assertThat(document.path("components").path("schemas").has(schemaName))
                    .as("schema %s", schemaName)
                    .isTrue();
            var root = JSON.createObjectNode();
            root.put("$ref", "#/components/schemas/" + schemaName);
            root.set("components", document.get("components"));
            JsonSchema schema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7)
                    .getSchema(
                            root,
                            SchemaValidatorsConfig.builder()
                                    .formatAssertionsEnabled(true)
                                    .build());
            return schema.validate(tree(payload));
        }

        String example(String message) {
            return document.path("components")
                    .path("messages")
                    .path(message)
                    .path("examples")
                    .path(0)
                    .path("payload")
                    .toString();
        }

        Set<String> sentMessages() {
            Set<String> names = new HashSet<>();
            document.path("operations").forEach(operation -> {
                if ("send".equals(operation.path("action").asText())) {
                    operation.path("messages").forEach(message -> {
                        String reference = message.path("$ref").asText();
                        names.add(reference.substring(reference.lastIndexOf('/') + 1));
                    });
                }
            });
            return names;
        }
    }
}

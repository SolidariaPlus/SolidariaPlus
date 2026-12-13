package com.solidariaplus.membership.smartkyconboarding.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondCertified;
import com.solidariaplus.membership.smartkyconboarding.domain.event.BondRejected;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycDocumentAccessed;
import com.solidariaplus.membership.smartkyconboarding.domain.event.KycFileReady;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ActorRole;
import com.solidariaplus.membership.smartkyconboarding.domain.model.Audience;
import com.solidariaplus.membership.smartkyconboarding.domain.model.AuditRecord;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondReasonCode;
import com.solidariaplus.membership.smartkyconboarding.domain.model.BondType;
import com.solidariaplus.membership.smartkyconboarding.domain.model.ExtractionMode;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * What MS-02 writes to the outbox (and the relay Lambda puts on Kafka) must satisfy the AsyncAPI contract, because
 * MS-01 and MS-15 consume exactly that shape (KAN-15 §3.3).
 */
class AsyncApiContractTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final UUID EVENT_ID = UUID.fromString("0193a1e0-0a01-7b2c-8d3e-4f5a6b7c8d01");
    private static final UUID FILE_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a90");
    private static final UUID MEMBER_ID = UUID.fromString("0192f3a0-7c41-7b2e-9a4d-3f5e8c1b2a91");

    private final JsonNode document = load();

    @Test
    void kycFileReadyMatchesTheContract() throws IOException {
        String event = CloudEventJson.serialize(
                new KycFileReady(EVENT_ID, FILE_ID, MEMBER_ID, ExtractionMode.TEXT_ONLY, NOW, Audience.TELLER));

        assertThat(violations("KycFileReadyEvent", event)).isEmpty();
        assertThat(JSON.readTree(event).get("subject").asText()).isEqualTo(FILE_ID.toString());
    }

    @Test
    void bondDecisionsMatchTheContractAndAreKeyedByMember() throws IOException {
        String certified =
                CloudEventJson.serialize(new BondCertified(EVENT_ID, MEMBER_ID, FILE_ID, BondType.NEIGHBOURHOOD, NOW));
        String rejected = CloudEventJson.serialize(
                new BondRejected(EVENT_ID, MEMBER_ID, FILE_ID, BondReasonCode.EVIDENCE_MISSING, NOW));

        assertThat(violations("BondCertifiedEvent", certified)).isEmpty();
        assertThat(violations("BondRejectedEvent", rejected)).isEmpty();
        assertThat(JSON.readTree(certified).get("subject").asText()).isEqualTo(MEMBER_ID.toString());
        assertThat(JSON.readTree(rejected).get("subject").asText()).isEqualTo(MEMBER_ID.toString());
    }

    @Test
    void documentAccessIsPublishedAsAnAuditRecord() throws IOException {
        AuditRecord audit = new AuditRecord(
                EVENT_ID,
                "ACCESS",
                "KYC_DOCUMENT_ACCESSED",
                "teller-sub",
                ActorRole.TELLER,
                "KycFile",
                FILE_ID,
                "SUCCESS",
                NOW);

        String event = CloudEventJson.serialize(new KycDocumentAccessed(EVENT_ID, audit));

        assertThat(violations("AuditRecordEvent", event)).isEmpty();
        assertThat(JSON.readTree(event).get("subject").asText()).isEqualTo(FILE_ID.toString());
    }

    @Test
    void theContractExamplesAreValidAgainstTheirOwnSchemas() throws IOException {
        for (String message : List.of("KycFileReady", "BondCertified", "BondRejected", "AuditRecord")) {
            String example = document.path("components")
                    .path("messages")
                    .path(message)
                    .path("examples")
                    .path(0)
                    .path("payload")
                    .toString();
            assertThat(violations(message + "Event", example)).as(message).isEmpty();
        }
    }

    @Test
    void publishedEventsCarryNoPersonalData() {
        String all = CloudEventJson.serialize(new KycFileReady(
                        EVENT_ID, FILE_ID, MEMBER_ID, ExtractionMode.AI_ASSISTED, NOW, Audience.TELLER))
                + CloudEventJson.serialize(new BondCertified(EVENT_ID, MEMBER_ID, FILE_ID, BondType.FAMILY_GROUP, NOW));

        assertThat(all).doesNotContain("idNumber", "names", "birthDate", "expiryDate");
    }

    private Set<ValidationMessage> violations(String schemaName, String payload) throws IOException {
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
        return schema.validate(JSON.readTree(payload));
    }

    private static JsonNode load() {
        try {
            return new YAMLMapper()
                    .readTree(Path.of(System.getProperty("contracts.dir", "../../../contracts"))
                            .resolve("asyncapi/smart-kyc-onboarding.asyncapi.yaml")
                            .toFile());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

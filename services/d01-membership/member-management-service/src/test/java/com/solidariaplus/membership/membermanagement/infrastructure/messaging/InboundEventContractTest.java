package com.solidariaplus.membership.membermanagement.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.apache.kafka.common.errors.RecordTooLargeException;
import org.apache.kafka.common.errors.TimeoutException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** The six consumed events of the AsyncAPI contract, and records that break it. */
@Tag("contract")
class InboundEventContractTest {
    private static final Path CONTRACT = Path.of(
            System.getProperty("contracts.dir", "../../../contracts"), "asyncapi/member-management.asyncapi.yaml");

    private final JsonMapper mapper = JsonMapper.builder().build();

    @ParameterizedTest
    @ValueSource(
            strings = {
                "BondCertified",
                "BondRejected",
                "MemberInArrears",
                "ArrearsCleared",
                "MemberDelinquent",
                "DelinquencyCleared"
            })
    void acceptsTheExampleOfTheContractAndRequiresEveryFieldOfItsSchema(String name) throws IOException {
        var document = new YAMLMapper().readTree(CONTRACT.toFile()).path("components");
        String example = document.path("messages")
                .path(name)
                .path("examples")
                .path(0)
                .path("payload")
                .toString();

        assertThat(InboundEventContract.validate(parse(example))).isNotNull();

        for (var field : document.path("schemas").path(name + "Data").path("required")) {
            assertRejected(
                    example,
                    event -> ((ObjectNode) event.get("data")).remove(field.asText()),
                    "data." + field.asText());
        }
    }

    @Test
    void rejectsAnotherProducerEnvelopeVersionOrMajorVersion() throws IOException {
        String example = example("ArrearsCleared");

        assertRejected(example, event -> event.put("source", "/services/other"), "source");
        assertRejected(example, event -> event.put("specversion", "0.3"), "specversion");
        assertRejected(example, event -> event.remove("id"), "id");
        assertRejected(example, event -> event.put("type", "ec.solidariaplus.deposits.ArrearsCleared.v2"), "version");
    }

    @Test
    void ignoresTheOtherEventsOfTheTopics() {
        assertThat(InboundEventContract.validate(parse("{\"type\":\"ec.solidariaplus.deposits.SomethingElse.v1\"}")))
                .isNull();
    }

    @Test
    void namesTheFaultyFieldWithoutQuotingItsValue() throws IOException {
        ObjectNode event = (ObjectNode) mapper.readTree(example("ArrearsCleared"));
        ((ObjectNode) event.get("data")).put("memberId", "Maria Perez 1710034065");

        assertThatThrownBy(() -> InboundEventContract.validate(parse(event.toString())))
                .isInstanceOf(InvalidEventException.class)
                .hasMessage("Invalid field: data.memberId");
    }

    @Test
    void parksOnlyRecordsThatKafkaCanNeverAccept() {
        assertThat(OutboxRelay.isUnsendable(new IllegalStateException(new RecordTooLargeException())))
                .isTrue();
        assertThat(OutboxRelay.isUnsendable(new IllegalStateException(new TimeoutException())))
                .isFalse();
    }

    private String example(String name) throws IOException {
        return new YAMLMapper()
                .readTree(CONTRACT.toFile())
                .path("components")
                .path("messages")
                .path(name)
                .path("examples")
                .path(0)
                .path("payload")
                .toString();
    }

    private IncomingCloudEvent parse(String json) {
        return mapper.readValue(json, IncomingCloudEvent.class);
    }

    private void assertRejected(String example, Consumer<ObjectNode> change, String reason) {
        ObjectNode event = (ObjectNode) mapper.readTree(example);
        change.accept(event);

        assertThatThrownBy(() -> InboundEventContract.validate(parse(event.toString())))
                .isInstanceOf(InvalidEventException.class)
                .hasMessageContaining(reason);
    }
}

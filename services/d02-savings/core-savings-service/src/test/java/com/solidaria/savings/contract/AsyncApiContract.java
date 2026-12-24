package com.solidaria.savings.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SchemaValidatorsConfig;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Set;

/** Reads the AsyncAPI documents of {@code contracts/} and validates messages against their schemas. */
final class AsyncApiContract {

    private static final YAMLMapper YAML = new YAMLMapper();

    private final JsonNode document;

    private AsyncApiContract(JsonNode document) {
        this.document = document;
    }

    static AsyncApiContract of(String service) {
        Path path = Path.of(
                System.getProperty("contracts.dir", "../../../contracts"), "asyncapi/" + service + ".asyncapi.yaml");
        try {
            return new AsyncApiContract(YAML.readTree(path.toFile()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Payload of the first example of a message, as JSON text. */
    String example(String message) {
        return document.path("components")
                .path("messages")
                .path(message)
                .path("examples")
                .path(0)
                .path("payload")
                .toString();
    }

    Set<ValidationMessage> validate(String schema, String json) {
        ObjectNode root = YAML.createObjectNode();
        root.put("$ref", "#/components/schemas/" + schema);
        root.set("components", document.path("components"));
        SchemaValidatorsConfig config =
                SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build();
        try {
            return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
                    .getSchema(root, config)
                    .validate(YAML.readTree(json));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

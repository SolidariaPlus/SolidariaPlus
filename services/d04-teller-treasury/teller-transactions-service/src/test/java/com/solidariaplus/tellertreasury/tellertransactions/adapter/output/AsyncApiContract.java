package com.solidariaplus.tellertreasury.tellertransactions.adapter.output;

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

/** Schemas of the published AsyncAPI contract of MS-08. */
final class AsyncApiContract {

    private static final YAMLMapper YAML = new YAMLMapper();
    private static final Path FILE = Path.of("../../../contracts/asyncapi/teller-transactions.asyncapi.yaml");

    private AsyncApiContract() {}

    static Set<ValidationMessage> validate(String schema, String json) {
        try {
            JsonNode document = YAML.readTree(FILE.toFile());
            ObjectNode root = YAML.createObjectNode();
            root.put("$ref", "#/components/schemas/" + schema);
            root.set("components", document.path("components"));
            SchemaValidatorsConfig config = SchemaValidatorsConfig.builder()
                    .formatAssertionsEnabled(true)
                    .build();
            return JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
                    .getSchema(root, config)
                    .validate(YAML.readTree(json));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

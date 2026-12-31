package com.solidariaplus.tellertreasury.vaultreconciliation;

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

/** Schemas of the published AsyncAPI contract of MS-09. */
final class AsyncApiContract {

    private static final YAMLMapper YAML = new YAMLMapper();
    private static final Path FILE = Path.of("../../../contracts/asyncapi/vault-reconciliation.asyncapi.yaml");

    private AsyncApiContract() {}

    static Set<ValidationMessage> validate(String message, String json) {
        try {
            JsonNode components = YAML.readTree(FILE.toFile()).path("components");
            ObjectNode root = YAML.createObjectNode();
            root.put("$ref", "#/components/messages/" + message + "/payload");
            root.set("components", components);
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

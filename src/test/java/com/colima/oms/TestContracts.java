package com.colima.oms;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

// Checks Kafka messages against the AsyncAPI contract in contracts/
public final class TestContracts {

    private static final Path COMMANDS = Path.of("contracts/oms-order-commands.yaml");

    private static final Path EVENTS = Path.of("contracts/oms-order-events.yaml");

    private TestContracts() {
    }

    public static void assertMatchesEventContract(String message) {
        assertMatches(EVENTS, "OrderEvent", message);
    }

    public static void assertMatchesCommandContract(String schemaName, String message) {
        assertMatches(COMMANDS, schemaName, message);
    }

    private static void assertMatches(Path contract, String schemaName, String message) {
        assertThat(schema(contract, schemaName).validate(message, InputFormat.JSON,
                context -> context.executionConfig(config -> config.formatAssertionsEnabled(true))))
                .as("%s: %s", schemaName, message)
                .isEmpty();
    }

    // The contract itself is the schema document, pointing at one of its components
    private static Schema schema(Path file, String name) {
        try {
            ObjectNode contract = (ObjectNode) new YAMLMapper().readTree(file.toFile());
            contract.put("$ref", "#/components/schemas/" + name);
            return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                    .getSchema(new ObjectMapper().writeValueAsString(contract), InputFormat.JSON);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

package com.example.shipment.client;

import com.example.shipment.dto.ShipmentChanges;
import com.example.shipment.dto.ShipmentUpsertRequest;
import com.example.shipment.dto.ShipmentUpsertResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

@ExtendWith(OutputCaptureExtension.class)
class LocalShipmentToolClientTest {
    private final LocalShipmentToolClient client = new LocalShipmentToolClient();

    @Test
    void generatesDocumentedToolSchema() {
        var callbacks = ToolCallbacks.from(client);
        assertThat(callbacks).hasSize(1);
        var definition = callbacks[0].getToolDefinition();
        assertThat(definition.name()).isEqualTo("upsert_shipment");
        assertThat(definition.description()).contains("partial shipment update", "one PRO number",
            "only fields supplied or explicitly corrected", "success flag and the matching PRO number");

        var schema = JsonMapper.builder().build().readTree(definition.inputSchema());
        assertThat(schema.path("required").valueStream().map(JsonNode::asString))
            .containsExactlyInAnyOrder("proNumber", "changes");
        assertThat(schema.at("/properties/proNumber/type").asString()).isEqualTo("string");
        assertThat(schema.at("/properties/proNumber/description").asString()).contains("leading zeros");
        assertThat(schema.at("/properties/changes/description").asString()).contains("partial update");
        assertThat(schema.at("/properties/changes/properties/deliveryDate").isObject()).isTrue();
    }

    @Test
    void acceptsDeliveryOnlyPatchAndPreservesLeadingZeros() {
        var changes = new ShipmentChanges(null, null, null, null, null,
            LocalDate.of(2026, 12, 31), null, null, null, null, null, null);

        assertThat(client.upsertShipment(new ShipmentUpsertRequest("00748291635", changes)))
            .isEqualTo(new ShipmentUpsertResult("00748291635", true));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t"})
    void rejectsMissingOrBlankProNumber(String proNumber) {
        var changes = new ShipmentChanges(null, null, null, null, null,
            LocalDate.of(2026, 12, 31), null, null, null, null, null, null);

        assertThatIllegalArgumentException()
            .isThrownBy(() -> client.upsertShipment(new ShipmentUpsertRequest(proNumber, changes)))
            .withMessageContaining("PRO number");
    }

    @Test
    void rejectsAbsentAndEffectivelyEmptyPatches(CapturedOutput output) {
        var empty = new ShipmentChanges(new ShipmentChanges.Party(null, " "), null, "",
            null, "\t", null, " ", null, "", null, List.of(), Arrays.asList(null, " "));

        assertThatIllegalArgumentException()
            .isThrownBy(() -> client.upsertShipment(new ShipmentUpsertRequest("00748291635", null)))
            .withMessageContaining("shipment change");
        assertThatIllegalArgumentException()
            .isThrownBy(() -> client.upsertShipment(new ShipmentUpsertRequest("00748291635", empty)))
            .withMessageContaining("shipment change");
        assertThat(output.getAll()).doesNotContain("accepted locally");
    }

    @Test
    void logsCompleteAcceptedRequestAndResultWithProFirst(CapturedOutput output) {
        var changes = new ShipmentChanges(new ShipmentChanges.Party(null, "123 Synthetic Way"), null,
            " ", null, null, null, null, null, null, null, null, List.of("Use sample dock 7"));

        var request = new ShipmentUpsertRequest("00748291635", changes);
        var result = client.upsertShipment(request);

        assertThat(request.toString()).startsWith("ShipmentUpsertRequest[proNumber=00748291635, changes=")
            .contains("123 Synthetic Way", "Use sample dock 7");
        assertThat(result.toString()).isEqualTo("ShipmentUpsertResult[proNumber=00748291635, success=true]");
        assertThat(output.getAll()).contains("request=" + request + " result=" + result);
    }
}

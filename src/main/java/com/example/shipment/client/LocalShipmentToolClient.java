package com.example.shipment.client;

import com.example.shipment.dto.ShipmentChanges;
import com.example.shipment.dto.ShipmentUpsertRequest;
import com.example.shipment.dto.ShipmentUpsertResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import static org.springframework.util.StringUtils.hasText;

@Component
@Slf4j
public class LocalShipmentToolClient implements ShipmentToolClient {
    @Tool(name = "upsert_shipment", description = "Submit a partial shipment update for one PRO number. "
        + "Include only fields supplied or explicitly corrected for this shipment. "
        + "Returns a success flag and the matching PRO number when the update is accepted.")
    public ShipmentUpsertResult upsertShipment(
        @ToolParam(description = "Required string PRO number. Preserve leading zeros.") String proNumber,
        @ToolParam(description = "Supplied shipment fields for the partial update. Include at least one effective change.")
        ShipmentChanges changes
    ) {
        return upsertShipment(new ShipmentUpsertRequest(proNumber, changes));
    }

    @Override
    public ShipmentUpsertResult upsertShipment(ShipmentUpsertRequest request) {
        if (request == null || !hasText(request.proNumber())) {
            throw new IllegalArgumentException("A nonblank PRO number is required");
        }
        if (request.changes() == null || !request.changes().hasEffectiveChange()) {
            throw new IllegalArgumentException("At least one shipment change is required");
        }

        var result = new ShipmentUpsertResult(request.proNumber(), true);
        log.info("upsert_shipment accepted locally request={} result={}", request, result);
        return result;
    }
}

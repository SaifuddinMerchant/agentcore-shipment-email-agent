package com.example.shipment.client;

import com.example.shipment.dto.ShipmentUpsertRequest;
import com.example.shipment.dto.ShipmentUpsertResult;

public interface ShipmentToolClient {
    ShipmentUpsertResult upsertShipment(ShipmentUpsertRequest request);
}

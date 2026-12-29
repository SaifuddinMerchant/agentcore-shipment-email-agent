package com.example.shipment.dto;

public record ShipmentUpsertRequest(String proNumber, ShipmentChanges changes) {}

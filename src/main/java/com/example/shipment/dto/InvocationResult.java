package com.example.shipment.dto;

public record InvocationResult(String status, int matched, int processed, int review, int failed) {}

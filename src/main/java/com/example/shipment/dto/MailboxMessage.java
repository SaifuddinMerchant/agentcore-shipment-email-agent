package com.example.shipment.dto;

import java.time.Instant;

public record MailboxMessage(long uid, Instant receivedAt) {}

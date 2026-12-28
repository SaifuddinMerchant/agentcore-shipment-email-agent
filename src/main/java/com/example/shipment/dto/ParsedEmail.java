package com.example.shipment.dto;

import java.time.Instant;
import java.util.List;

public record ParsedEmail(long uid, Instant receivedAt, String subject, List<String> senders, String body,
                          List<EmailAttachment> pdfAttachments, List<EmailAttachment> wordAttachments) {
    public ParsedEmail {
        senders = List.copyOf(senders);
        pdfAttachments = List.copyOf(pdfAttachments);
        wordAttachments = List.copyOf(wordAttachments);
    }
}

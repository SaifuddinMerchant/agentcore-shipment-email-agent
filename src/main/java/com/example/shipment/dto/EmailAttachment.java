package com.example.shipment.dto;

public record EmailAttachment(Format format, byte[] bytes) {
    public EmailAttachment {
        bytes = bytes.clone();
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }

    public enum Format {
        PDF, DOC, DOCX
    }
}

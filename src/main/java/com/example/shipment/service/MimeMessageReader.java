package com.example.shipment.service;

import com.example.shipment.dto.EmailAttachment;
import com.example.shipment.dto.EmailAttachment.Format;
import com.example.shipment.dto.MailboxMessage;
import com.example.shipment.dto.ParsedEmail;
import jakarta.activation.DataSource;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.apache.commons.mail2.jakarta.util.MimeMessageParser;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Component
public class MimeMessageReader {
    public ParsedEmail read(MailboxMessage metadata, Message message) throws MessagingException, IOException {
        if (!(message instanceof MimeMessage mimeMessage)) {
            throw new MessagingException("Expected a MIME message");
        }
        var parsed = new MimeMessageParser(mimeMessage).parse();
        var pdf = new ArrayList<EmailAttachment>();
        var word = new ArrayList<EmailAttachment>();
        for (var source : parsed.getAttachmentList()) {
            Format format = attachmentFormat(source);
            if (format != null) {
                try (var stream = source.getInputStream()) {
                    var attachment = new EmailAttachment(format, stream.readAllBytes());
                    (format == Format.PDF ? pdf : word).add(attachment);
                }
            }
        }

        String body = "";
        if (parsed.hasPlainContent()) {
            body = parsed.getPlainContent();
        } else if (parsed.hasHtmlContent()) {
            body = Jsoup.parse(parsed.getHtmlContent()).body().text().replaceAll("[\\p{Z}\\s]+", " ").strip();
        }
        var from = message.getFrom();
        var senders = from == null ? List.<String>of() : Arrays.stream(from).map(Object::toString).toList();
        return new ParsedEmail(metadata.uid(), metadata.receivedAt(), parsed.getSubject(), senders, body, pdf, word);
    }

    private Format attachmentFormat(DataSource source) {
        return switch (source.getContentType().strip().toLowerCase(Locale.ROOT)) {
            case "application/pdf" -> Format.PDF;
            case "application/msword" -> Format.DOC;
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> Format.DOCX;
            // Jakarta Mail defaults a missing Content-Type to text/plain.
            case "text/plain", "application/octet-stream", "application/unknown" -> formatFromFilename(source.getName());
            default -> null;
        };
    }

    private Format formatFromFilename(String filename) {
        if (filename == null) {
            return null;
        }
        String name = filename.toLowerCase(Locale.ROOT);
        int extension = name.lastIndexOf('.');
        return switch (extension < 0 ? "" : name.substring(extension)) {
            case ".pdf" -> Format.PDF;
            case ".doc" -> Format.DOC;
            case ".docx" -> Format.DOCX;
            default -> null;
        };
    }
}

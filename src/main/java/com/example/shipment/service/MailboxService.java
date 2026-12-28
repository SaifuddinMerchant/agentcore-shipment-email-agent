package com.example.shipment.service;

import com.example.shipment.client.MailboxClient;
import com.example.shipment.dto.InvocationResult;
import com.example.shipment.dto.MailboxMessage;
import com.example.shipment.dto.ParsedEmail;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailboxService {
    private final MailboxClient mailbox;
    private final MimeMessageReader messageReader;

    /** Calls the consumer synchronously for each fully parsed email while the inbox is open. */
    public InvocationResult processEligibleMessages(Consumer<ParsedEmail> consumer) {
        try (var inbox = mailbox.open()) {
            var snapshot = inbox.snapshot().stream()
                .sorted(Comparator.comparing(MailboxMessage::receivedAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingLong(MailboxMessage::uid))
                .toList();

            int failed = 0;
            int review = 0;
            for (var message : snapshot) {
                ParsedEmail email;
                try {
                    if (message.receivedAt() == null) {
                        throw new MessagingException("Gmail receipt time unavailable");
                    }
                    email = messageReader.read(message, inbox.read(message.uid()));
                } catch (MessagingException | IOException | RuntimeException failure) {
                    log.warn("Gmail message read failed for UID {} ({})\n{}", message.uid(),
                        failure.getClass().getSimpleName(), stackTraceWithoutMessages(failure));
                    try {
                        inbox.labelForReview(message.uid());
                        review++;
                    } catch (MessagingException | RuntimeException labelFailure) {
                        log.error("Gmail review label failed for UID {} ({})\n{}", message.uid(),
                            labelFailure.getClass().getSimpleName(), stackTraceWithoutMessages(labelFailure));
                        failed++;
                    }
                    continue;
                }
                log.info("Gmail body preview for UID {}: {} [PDF attachments={}, Word attachments={}]",
                    email.uid(), preview(email.body()), email.pdfAttachments().size(), email.wordAttachments().size());
                consumer.accept(email);
            }
            String status = failed == 0 ? "COMPLETED" : "PARTIAL_FAILURE";
            return new InvocationResult(status, snapshot.size(), 0, review, failed);
        } catch (MessagingException | RuntimeException failure) {
            log.warn("Gmail mailbox access failed ({})\n{}", failure.getClass().getSimpleName(),
                stackTraceWithoutMessages(failure));
            throw new IllegalStateException("Gmail mailbox access failed");
        }
    }

    private static String stackTraceWithoutMessages(Throwable failure) {
        // Decoder and server exception messages can contain raw mail data.
        var trace = new StringBuilder();
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        appendTrace(trace, failure, "", "", visited);
        return trace.toString().stripTrailing();
    }

    private static void appendTrace(StringBuilder trace, Throwable failure, String indent,
                                    String prefix, Set<Throwable> visited) {
        trace.append(indent).append(prefix).append(failure.getClass().getName());
        if (!visited.add(failure)) {
            trace.append(" [already logged]\n");
            return;
        }
        trace.append('\n');
        for (var frame : failure.getStackTrace()) {
            trace.append(indent).append("\tat ").append(frame).append('\n');
        }
        for (var suppressed : failure.getSuppressed()) {
            appendTrace(trace, suppressed, indent + "\t", "Suppressed: ", visited);
        }
        if (failure.getCause() != null) {
            appendTrace(trace, failure.getCause(), indent, "Caused by: ", visited);
        }
    }

    private String preview(String body) {
        var preview = new StringBuilder();
        body.codePoints().limit(60).forEach(codePoint -> {
            int type = Character.getType(codePoint);
            if (Character.isISOControl(codePoint) || type == Character.LINE_SEPARATOR
                    || type == Character.PARAGRAPH_SEPARATOR) {
                preview.append(' ');
            } else {
                preview.appendCodePoint(codePoint);
            }
        });
        return preview.toString();
    }
}

package com.example.shipment.service;

import com.example.shipment.client.MailboxClient;
import com.example.shipment.dto.InvocationResult;
import com.example.shipment.dto.MailboxMessage;
import com.example.shipment.dto.ParsedEmail;
import com.example.shipment.dto.ShipmentOutcome;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.Objects;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailboxService {
    private final MailboxClient mailbox;
    private final MimeMessageReader messageReader;

    /** Processes and labels each email synchronously while the inbox is open. */
    public InvocationResult processEligibleMessages(Function<ParsedEmail, ShipmentOutcome> processor) {
        try (var inbox = mailbox.open()) {
            var snapshot = inbox.snapshot().stream()
                .sorted(Comparator.comparing(MailboxMessage::receivedAt,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparingLong(MailboxMessage::uid))
                .toList();

            int processed = 0;
            int failed = 0;
            int review = 0;
            for (var message : snapshot) {
                var outcome = processMessage(inbox, message, processor);
                boolean needsReview = outcome == ShipmentOutcome.REVIEW;
                try {
                    if (needsReview) {
                        inbox.labelForReview(message.uid());
                        review++;
                    } else {
                        inbox.labelProcessed(message.uid());
                        processed++;
                    }
                    log.info("Gmail labeled UID {} ({})", message.uid(), outcome);
                } catch (MessagingException | RuntimeException failure) {
                    log.error("Gmail {} label failed for UID {} ({})", needsReview ? "review" : "processed",
                        message.uid(), failure.getClass().getSimpleName());
                    failed++;
                }
            }
            String status = failed == 0 ? "COMPLETED" : "PARTIAL_FAILURE";
            return new InvocationResult(status, snapshot.size(), processed, review, failed);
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

    private ShipmentOutcome processMessage(MailboxClient.Inbox inbox, MailboxMessage message,
            Function<ParsedEmail, ShipmentOutcome> processor) {
        ParsedEmail email;
        try {
            if (message.receivedAt() == null) {
                throw new MessagingException("Gmail receipt time unavailable");
            }
            email = messageReader.read(message, inbox.read(message.uid()));
        } catch (MessagingException | IOException | RuntimeException failure) {
            log.warn("Gmail message read failed for UID {} ({})\n{}", message.uid(),
                failure.getClass().getSimpleName(), stackTraceWithoutMessages(failure));
            return ShipmentOutcome.REVIEW;
        }
        log.info("Gmail parsed UID {} [PDF attachments={}, Word attachments={}]",
            email.uid(), email.pdfAttachments().size(), email.wordAttachments().size());
        try {
            return Objects.requireNonNull(processor.apply(email));
        } catch (RuntimeException failure) {
            log.warn("Gmail shipment processing failed for UID {} ({})", email.uid(), failure.getClass().getSimpleName());
            return ShipmentOutcome.REVIEW;
        }
    }
}

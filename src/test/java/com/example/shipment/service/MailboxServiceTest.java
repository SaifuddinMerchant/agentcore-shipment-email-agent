package com.example.shipment.service;

import com.example.shipment.client.MailboxClient;
import com.example.shipment.dto.InvocationResult;
import com.example.shipment.dto.MailboxMessage;
import com.example.shipment.dto.ParsedEmail;
import com.example.shipment.dto.ShipmentOutcome;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Instant;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class MailboxServiceTest {
    @Test
    void handsOffInReceiptOrderAndContinuesAfterReadAndLabelFailures(CapturedOutput output) throws Exception {
        var inbox = mock(MailboxClient.Inbox.class);
        var receipt = Instant.parse("2026-01-02T03:04:05Z");
        var snapshot = LongStream.iterate(12, uid -> uid > 0, uid -> uid - 1)
            .mapToObj(uid -> new MailboxMessage(uid, uid == 12 ? receipt.minusSeconds(1) : receipt))
            .toList();
        when(inbox.snapshot()).thenReturn(snapshot);
        when(inbox.read(anyLong())).thenReturn(message("Synthetic short body"));
        var readFailure = new MessagingException("synthetic private tag", new IOException("private cause detail"));
        readFailure.addSuppressed(new IllegalStateException("private suppressed detail"));
        when(inbox.read(5)).thenThrow(readFailure);
        when(inbox.read(8)).thenReturn(undecodableAttachment());
        when(inbox.read(9)).thenThrow(new MessagingException("synthetic private tag"));
        doThrow(new IllegalStateException("synthetic private tag")).when(inbox).labelForReview(9);
        @SuppressWarnings("unchecked")
        var processor = (java.util.function.Function<ParsedEmail, ShipmentOutcome>) mock(java.util.function.Function.class);
        when(processor.apply(any())).thenAnswer(call -> switch (Math.toIntExact(call.<ParsedEmail>getArgument(0).uid())) {
            case 1 -> ShipmentOutcome.UNRELATED;
            case 3 -> ShipmentOutcome.REVIEW;
            case 4 -> throw new IllegalStateException("synthetic processor detail");
            default -> ShipmentOutcome.PROCESSED;
        });
        doThrow(new MessagingException("synthetic processed label detail")).when(inbox).labelProcessed(6);

        var result = new MailboxService(() -> inbox, new MimeMessageReader()).processEligibleMessages(processor);

        assertThat(result).isEqualTo(new InvocationResult("PARTIAL_FAILURE", 12, 6, 4, 2));
        var calls = inOrder(inbox, processor);
        calls.verify(inbox).snapshot();
        for (long uid : new long[]{12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11}) {
            calls.verify(inbox).read(uid);
            if (uid == 5 || uid == 8 || uid == 9) {
                calls.verify(inbox).labelForReview(uid);
            } else {
                calls.verify(processor).apply(argThat(email -> email.uid() == uid));
                if (uid == 3 || uid == 4) {
                    calls.verify(inbox).labelForReview(uid);
                } else {
                    calls.verify(inbox).labelProcessed(uid);
                }
            }
        }
        calls.verify(inbox).close();
        verifyNoMoreInteractions(inbox, processor);
        assertThat(output).contains("UID 5 (MessagingException)",
                "UID 8 (DecodingException)",
                "UID 6 [PDF attachments=0, Word attachments=0]",
                "at com.example.shipment.service.MimeMessageReader.read(",
                "Caused by: java.io.IOException", "Suppressed: java.lang.IllegalStateException")
            .containsPattern("ERROR[^\r\n]+Gmail review label failed for UID 9 \\(IllegalStateException\\)")
            .doesNotContain("synthetic private tag", "private cause detail", "private suppressed detail",
                "Synthetic short body", "private-document.pdf", "synthetic processor detail", "synthetic processed label detail");
    }

    @Test
    void logsOnlyAttachmentCountsAndSafeMetadata(CapturedOutput output) throws Exception {
        var inbox = mock(MailboxClient.Inbox.class);
        when(inbox.snapshot()).thenReturn(List.of(new MailboxMessage(7, Instant.EPOCH)));
        String privateBody = "sample@example.test\nPrivate shipment details";
        var mixed = new MimeMultipart();
        var body = new MimeBodyPart();
        body.setText(privateBody, "UTF-8");
        mixed.addBodyPart(body);
        for (String type : List.of("application/pdf", "application/msword",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "image/png")) {
            var attachment = new MimeBodyPart(new ByteArrayInputStream(
                ("Content-Type: " + type + "\r\nContent-Disposition: attachment; filename=private-name\r\n"
                    + "\r\nprivate-content").getBytes(StandardCharsets.US_ASCII)));
            mixed.addBodyPart(attachment);
        }
        var message = new MimeMessage(Session.getInstance(new Properties()));
        message.setFrom("sender@example.test");
        message.setSubject("Private subject");
        message.setContent(mixed);
        message.saveChanges();
        when(inbox.read(7)).thenReturn(message);

        var result = new MailboxService(() -> inbox, new MimeMessageReader()).processEligibleMessages(email -> ShipmentOutcome.UNRELATED);

        assertThat(result).isEqualTo(new InvocationResult("COMPLETED", 1, 1, 0, 0));
        assertThat(output).contains("UID 7 [PDF attachments=1, Word attachments=2]")
            .doesNotContain("sample@example.test", "sender@example.test", "Private subject",
                "Private shipment details", "private-name", "private-content");
        verify(inbox, never()).labelForReview(anyLong());
    }

    @Test
    void sanitizesMailboxAccessFailure(CapturedOutput output) {
        MailboxClient mailbox = () -> {
            throw new MessagingException("synthetic private tag");
        };

        assertThatThrownBy(() -> new MailboxService(mailbox, new MimeMessageReader())
                .processEligibleMessages(email -> ShipmentOutcome.UNRELATED))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Gmail mailbox access failed")
            .hasNoCause();
        assertThat(output).doesNotContain("synthetic private tag");
    }

    private MimeMessage undecodableAttachment() throws MessagingException {
        String source = """
            MIME-Version: 1.0
            Content-Type: multipart/mixed; boundary=outer

            --outer
            Content-Type: text/plain

            Synthetic body
            --outer
            Content-Type: multipart/mixed; boundary=inner

            --inner
            Content-Type: application/pdf
            Content-Transfer-Encoding: base64

            AQID
            --inner
            Content-Type: application/pdf
            Content-Disposition: attachment; filename=private-document.pdf
            Content-Transfer-Encoding: base64

            A
            --inner--
            --outer--
            """;
        return new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(
            source.replace("\n", "\r\n").getBytes(StandardCharsets.US_ASCII)));
    }

    private MimeMessage message(String body) throws Exception {
        var message = new MimeMessage(Session.getInstance(new Properties()));
        message.setText(body, "UTF-8");
        return message;
    }
}

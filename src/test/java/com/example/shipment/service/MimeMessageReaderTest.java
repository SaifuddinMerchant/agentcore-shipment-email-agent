package com.example.shipment.service;

import com.example.shipment.dto.EmailAttachment.Format;
import com.example.shipment.dto.MailboxMessage;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MimeMessageReaderTest {
    private final MimeMessageReader reader = new MimeMessageReader();
    private final MailboxMessage metadata = new MailboxMessage(42, Instant.EPOCH);

    @Test
    void usesFirstPlainBodyAndCollectsSupportedDocumentsFromNestedParts() throws Exception {
        var message = mime("""
            From: Sender <sender@example.test>
            Subject: Synthetic pickup
            MIME-Version: 1.0
            Content-Type: multipart/mixed; boundary=outer

            --outer
            Content-Type: multipart/alternative; boundary=alternative

            --alternative
            Content-Type: text/plain; charset=UTF-8
            Content-Transfer-Encoding: quoted-printable

            Caf=C3=A9 pickup
            --alternative
            Content-Type: multipart/related; boundary=related

            --related
            Content-Type: text/html; charset=UTF-8

            <p>HTML alternative</p><img src="cid:logo">
            --related
            Content-Type: image/png
            Content-ID: <logo>
            Content-Transfer-Encoding: base64

            eA==
            --related
            Content-Type: application/pdf
            Content-Disposition: inline
            Content-Transfer-Encoding: base64

            AP9h
            --related--
            --alternative--
            --outer
            Content-Type: text/plain; charset=UTF-8

            Additional mixed text part
            --outer
            Content-Type: text/plain
            Content-Disposition: attachment; filename=details.txt

            Attachment contents
            --outer
            Content-Type: application/msword
            Content-Transfer-Encoding: base64

            bW9jaw==
            --outer
            Content-Type: application/octet-stream
            Content-Disposition: attachment; filename=sample.DOCX
            Content-Transfer-Encoding: base64

            AQID
            --outer--
            """);

        var email = reader.read(metadata, message);
        assertThat(email.uid()).isEqualTo(42);
        assertThat(email.receivedAt()).isEqualTo(Instant.EPOCH);
        assertThat(email.subject()).isEqualTo("Synthetic pickup");
        assertThat(email.senders()).containsExactly("Sender <sender@example.test>");
        assertThat(email.body()).isEqualTo("Café pickup");
        assertThat(email.pdfAttachments()).singleElement().satisfies(pdf -> {
            assertThat(pdf.format()).isEqualTo(Format.PDF);
            assertThat(pdf.bytes()).containsExactly(0, -1, 97);
            pdf.bytes()[0] = 10;
            assertThat(pdf.bytes()).containsExactly(0, -1, 97);
        });
        assertThat(email.wordAttachments()).satisfiesExactly(doc -> {
            assertThat(doc.format()).isEqualTo(Format.DOC);
            assertThat(doc.bytes()).containsExactly(109, 111, 99, 107);
        }, docx -> {
            assertThat(docx.format()).isEqualTo(Format.DOCX);
            assertThat(docx.bytes()).containsExactly(1, 2, 3);
        });
    }

    @Test
    void readsAnAttachmentOnlyMessageWithMissingContentType() throws Exception {
        var message = mime("""
            MIME-Version: 1.0
            Content-Disposition: attachment; filename=sample.pdf
            Content-Transfer-Encoding: base64

            AQID
            """);

        var email = reader.read(metadata, message);
        assertThat(email.body()).isEmpty();
        assertThat(email.pdfAttachments()).singleElement()
            .satisfies(pdf -> assertThat(pdf.bytes()).containsExactly(1, 2, 3));
        assertThat(email.wordAttachments()).isEmpty();
    }

    @Test
    void convertsHtmlToPlainTextWithSpacingAndWithoutResourceAccess() throws Exception {
        var message = mime("""
            MIME-Version: 1.0
            Content-Type: text/html; charset=UTF-8

            <html><head><title>Hidden title</title><style>p { color: red; }</style></head>
            <body><p>Pickup &amp; delivery<br>Dock&nbsp;7</p><p>Next <b>stop</b></p>
            <!-- hidden comment --><script>hiddenScript()</script>
            <img src="http://127.0.0.1:1/logo" alt="Logo"><a href="http://127.0.0.1:1/details">Details</a>
            </body></html>
            """);

        assertThat(reader.read(metadata, message).body()).isEqualTo("Pickup & delivery Dock 7 Next stop Details");
    }

    @Test
    void convertsHtmlFragmentsWithoutRequiringDocumentTags() throws Exception {
        var message = mime("""
            MIME-Version: 1.0
            Content-Type: text/html; charset=UTF-8

            <div>First</div><div>Second</div>
            """);

        assertThat(reader.read(metadata, message).body()).isEqualTo("First Second");
    }

    @Test
    void normalizesPreformattedHtmlAndDecodesHtml5Entities() throws Exception {
        var message = mime("""
            MIME-Version: 1.0
            Content-Type: text/html; charset=UTF-8

            <pre>Dock   7
            Weight &leq; 500 kg</pre>
            """);

        assertThat(reader.read(metadata, message).body()).isEqualTo("Dock 7 Weight ≤ 500 kg");
    }

    private MimeMessage mime(String source) throws Exception {
        var bytes = source.replace("\n", "\r\n").getBytes(StandardCharsets.UTF_8);
        return new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(bytes));
    }
}

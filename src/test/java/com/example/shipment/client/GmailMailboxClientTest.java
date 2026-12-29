package com.example.shipment.client;

import com.example.shipment.config.GmailProperties;
import com.example.shipment.dto.MailboxMessage;
import jakarta.mail.Folder;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import org.eclipse.angus.mail.iap.Argument;
import org.eclipse.angus.mail.iap.Response;
import org.eclipse.angus.mail.imap.IMAPFolder;
import org.eclipse.angus.mail.imap.IMAPMessage;
import org.eclipse.angus.mail.imap.protocol.IMAPProtocol;
import org.eclipse.angus.mail.imap.protocol.IMAPResponse;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class GmailMailboxClientTest {
    private final Session session = mock(Session.class);
    private final Store store = mock(Store.class);
    private final IMAPFolder folder = mock(IMAPFolder.class);
    private final GmailProperties credentials = new GmailProperties("test-user", "test-password");

    @Test
    void configuresWholePartFetchesWithoutMarkingMessagesRead() {
        var settings = GmailMailboxClient.imapSession();

        assertThat(settings.getProperty("mail.imaps.partialfetch")).isEqualTo("false");
        assertThat(settings.getProperty("mail.imaps.peek")).isEqualTo("true");
    }

    @Test
    void searchesWithBothExclusionsAndAddsLabelsOnlyToTheSpecifiedUid() throws Exception {
        when(session.getStore("imaps")).thenReturn(store);
        when(store.getFolder("INBOX")).thenReturn(folder);
        var label = mock(Folder.class);
        when(store.getFolder("shipment-email-required-review")).thenReturn(label);
        var processedLabel = mock(Folder.class);
        when(store.getFolder("shipment-email-processed")).thenReturn(processedLabel);
        when(processedLabel.exists()).thenReturn(true);
        when(label.exists()).thenReturn(false, true);
        when(label.create(Folder.HOLDS_MESSAGES)).thenReturn(true);
        var protocol = mock(IMAPProtocol.class);
        var wire = new ByteArrayOutputStream();
        var serializer = new IMAPProtocol(new ByteArrayInputStream(new byte[0]),
            new PrintStream(wire), new Properties(), false);
        when(folder.doCommand(any())).thenAnswer(call ->
            call.<IMAPFolder.ProtocolCommand>getArgument(0).doCommand(protocol));
        when(protocol.command(eq("UID SEARCH"), any(Argument.class))).thenAnswer(call -> {
            int offset = wire.size();
            serializer.writeCommand("UID SEARCH", call.getArgument(1));
            String command = wire.toString(StandardCharsets.US_ASCII).substring(offset);
            String matches = command.contains(" X-GM-RAW ") ? "7 4294967295"
                : command.contains(" UID 7 ") ? "7" : "";
            return new Response[]{new IMAPResponse("* SEARCH " + matches), new IMAPResponse("A0 OK done")};
        });
        doAnswer(call -> serializer.writeCommand("UID STORE", call.getArgument(1)))
            .when(protocol).simpleCommand(eq("UID STORE"), any(Argument.class));

        var received = Instant.parse("2026-01-02T03:04:05Z");
        var message = mock(IMAPMessage.class);
        when(folder.getMessageByUID(7)).thenReturn(message);
        when(message.getReceivedDate()).thenReturn(Date.from(received));

        try (var inbox = new GmailMailboxClient(credentials, session).open()) {
            assertThat(inbox.snapshot()).containsExactly(new MailboxMessage(7, received),
                new MailboxMessage(4294967295L, null));
            assertThat(inbox.read(7)).isSameAs(message);
            inbox.labelForReview(7);
            inbox.labelProcessed(7);
            assertThatThrownBy(() -> inbox.labelForReview(4294967295L))
                .isInstanceOf(MessagingException.class)
                .hasMessage("Gmail label could not be confirmed");
        }

        assertThat(wire.toString(StandardCharsets.US_ASCII)).contains(
            "UID SEARCH X-GM-RAW \"in:inbox -label:shipment-email-processed -label:shipment-email-required-review\"",
            "UID STORE 7 +X-GM-LABELS (shipment-email-processed)\r\n",
            "UID SEARCH UID 7 X-GM-LABELS shipment-email-processed\r\n",
            "UID STORE 7 +X-GM-LABELS (shipment-email-required-review)\r\n",
            "UID SEARCH UID 7 X-GM-LABELS shipment-email-required-review\r\n",
            "UID STORE 4294967295 +X-GM-LABELS (shipment-email-required-review)\r\n");
        var calls = inOrder(store, folder);
        calls.verify(store).connect("imap.gmail.com", 993, "test-user", "test-password");
        calls.verify(folder).open(Folder.READ_WRITE);
        calls.verify(folder).close(false);
        calls.verify(store).close();
        verify(message).setPeek(true);
        verify(label).create(Folder.HOLDS_MESSAGES);
    }

    @Test
    void rejectsMissingCredentialsBeforeAccessingMail() {
        var client = new GmailMailboxClient(new GmailProperties(null, " "), session);

        assertThatThrownBy(client::open).isInstanceOf(MessagingException.class)
            .hasMessage("Gmail credentials are missing");
        verifyNoInteractions(session);
    }

    @Test
    void closesStoreWhenOpeningTheFolderFails() throws Exception {
        when(session.getStore("imaps")).thenReturn(store);
        when(store.getFolder("INBOX")).thenReturn(folder);
        doThrow(new MessagingException("synthetic failure")).when(folder).open(Folder.READ_WRITE);

        assertThatThrownBy(new GmailMailboxClient(credentials, session)::open)
            .isInstanceOf(MessagingException.class);
        verify(store).close();
    }
}

package com.example.shipment.client;

import com.example.shipment.config.GmailProperties;
import com.example.shipment.dto.MailboxMessage;
import jakarta.mail.Folder;
import jakarta.mail.FolderClosedException;
import jakarta.mail.Message;
import jakarta.mail.MessageRemovedException;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import org.eclipse.angus.mail.iap.Argument;
import org.eclipse.angus.mail.iap.ProtocolException;
import org.eclipse.angus.mail.iap.Response;
import org.eclipse.angus.mail.imap.IMAPFolder;
import org.eclipse.angus.mail.imap.IMAPMessage;
import org.eclipse.angus.mail.imap.protocol.IMAPResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;

@Component
@EnableConfigurationProperties(GmailProperties.class)
public class GmailMailboxClient implements MailboxClient {
    private static final String PROCESSED_LABEL = "shipment-email-processed";
    private static final String REVIEW_LABEL = "shipment-email-required-review";
    private static final String SEARCH_QUERY =
        "in:inbox -label:" + PROCESSED_LABEL + " -label:" + REVIEW_LABEL;

    private final GmailProperties credentials;
    private final Session session;

    @Autowired
    public GmailMailboxClient(GmailProperties credentials) {
        this(credentials, imapSession());
    }

    GmailMailboxClient(GmailProperties credentials, Session session) {
        this.credentials = credentials;
        this.session = session;
    }

    static Session imapSession() {
        var settings = new Properties();
        settings.setProperty("mail.imaps.ssl.checkserveridentity", "true");
        settings.setProperty("mail.imaps.connectiontimeout", "10000");
        settings.setProperty("mail.imaps.timeout", "30000");
        settings.setProperty("mail.imaps.writetimeout", "30000");
        settings.setProperty("mail.imaps.peek", "true");
        // Fetch each MIME part as a whole before Angus decodes its transfer encoding.
        settings.setProperty("mail.imaps.partialfetch", "false");
        return Session.getInstance(settings);
    }

    @Override
    public Inbox open() throws MessagingException {
        if (credentials.username() == null || credentials.username().isBlank()
                || credentials.appPassword() == null || credentials.appPassword().isBlank()) {
            throw new MessagingException("Gmail credentials are missing");
        }

        Store store = session.getStore("imaps");
        try {
            store.connect("imap.gmail.com", 993, credentials.username(), credentials.appPassword());
            var folder = (IMAPFolder) store.getFolder("INBOX");
            folder.open(Folder.READ_WRITE);
            return new GmailInbox(store, folder);
        } catch (MessagingException | RuntimeException failure) {
            try {
                store.close();
            } catch (MessagingException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    private record GmailInbox(Store store, IMAPFolder folder) implements Inbox {
        @Override
        public List<MailboxMessage> snapshot() throws MessagingException {
            var arguments = new Argument();
            arguments.writeAtom("X-GM-RAW");
            arguments.writeString(SEARCH_QUERY);
            long[] uids = search(arguments);

            var snapshot = new ArrayList<MailboxMessage>(uids.length);
            for (long uid : uids) {
                // A metadata failure leaves the UID in the snapshot for per-message review.
                Instant receivedAt = null;
                try {
                    var message = folder.getMessageByUID(uid);
                    if (message != null) {
                        var receivedDate = message.getReceivedDate();
                        if (receivedDate != null) {
                            receivedAt = receivedDate.toInstant();
                        }
                    }
                } catch (FolderClosedException failure) {
                    throw failure;
                } catch (MessagingException ignored) {
                    // The workflow attempts review when the receipt time is unavailable.
                }
                snapshot.add(new MailboxMessage(uid, receivedAt));
            }
            return List.copyOf(snapshot);
        }

        private long[] search(Argument arguments) throws MessagingException {
            return (long[]) folder.doCommand(protocol -> {
                Response[] responses = protocol.command("UID SEARCH", arguments);
                Response result = responses[responses.length - 1];
                var matched = new LinkedHashSet<Long>();
                if (result.isOK()) {
                    for (int index = 0; index < responses.length - 1; index++) {
                        if (responses[index] instanceof IMAPResponse response && response.keyEquals("SEARCH")) {
                            for (long uid = response.readLong(); uid > 0; uid = response.readLong()) {
                                matched.add(uid);
                            }
                            responses[index] = null;
                        }
                    }
                }
                protocol.notifyResponseHandlers(responses);
                protocol.handleResult(result);
                if (!result.isOK()) {
                    throw new ProtocolException("Gmail UID search failed");
                }
                return matched.stream().mapToLong(Long::longValue).toArray();
            });
        }

        @Override
        public Message read(long uid) throws MessagingException {
            var message = (IMAPMessage) folder.getMessageByUID(uid);
            if (message == null) {
                throw new MessageRemovedException();
            }
            message.setPeek(true);
            return message;
        }

        @Override
        public void labelProcessed(long uid) throws MessagingException {
            addLabel(uid, PROCESSED_LABEL);
        }

        @Override
        public void labelForReview(long uid) throws MessagingException {
            addLabel(uid, REVIEW_LABEL);
        }

        private void addLabel(long uid, String labelName) throws MessagingException {
            var label = store.getFolder(labelName);
            if (!label.exists() && !label.create(Folder.HOLDS_MESSAGES) && !label.exists()) {
                throw new MessagingException("Gmail label could not be created");
            }

            var arguments = new Argument();
            arguments.writeNumber(uid);
            arguments.writeAtom("+X-GM-LABELS");
            var labels = new Argument();
            labels.writeAtom(labelName);
            arguments.writeArgument(labels);
            folder.doCommand(protocol -> {
                protocol.simpleCommand("UID STORE", arguments);
                return null;
            });

            // UID STORE can return OK for a UID that was expunged after the snapshot.
            var confirmation = new Argument();
            confirmation.writeAtom("UID");
            confirmation.writeNumber(uid);
            confirmation.writeAtom("X-GM-LABELS");
            confirmation.writeAtom(labelName);
            if (Arrays.stream(search(confirmation)).noneMatch(match -> match == uid)) {
                throw new MessagingException("Gmail label could not be confirmed");
            }
        }

        @Override
        public void close() throws MessagingException {
            try (Store ignored = store) {
                folder.close(false);
            }
        }
    }
}

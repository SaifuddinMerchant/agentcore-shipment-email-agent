package com.example.shipment.client;

import com.example.shipment.dto.MailboxMessage;
import jakarta.mail.MessagingException;
import jakarta.mail.Message;

import java.util.List;

public interface MailboxClient {
    Inbox open() throws MessagingException;

    interface Inbox extends AutoCloseable {
        List<MailboxMessage> snapshot() throws MessagingException;

        Message read(long uid) throws MessagingException;

        void labelProcessed(long uid) throws MessagingException;

        void labelForReview(long uid) throws MessagingException;

        @Override
        void close() throws MessagingException;
    }
}

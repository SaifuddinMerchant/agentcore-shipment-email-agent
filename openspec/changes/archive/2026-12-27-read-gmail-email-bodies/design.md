# Design

## Context

The starter already routes `GET /ping` and `POST /invocations`. The single `ShipmentEmailAgent.processMailbox()` handler returns a placeholder `InvocationResult`. The Maven build already includes the Boot mail starter. See [proposal.md](proposal.md) for the scope and [the Gmail mailbox reading spec](specs/gmail-mailbox-reading/spec.md) for acceptance criteria.

## Goals / Non-Goals

Keep the runtime handler thin and give the workflow an offline mailbox seam. Retain only the UID and receipt date needed to order the snapshot, and read MIME bodies one message at a time. Document attachments and downstream shipment processing belong to later milestones.

## Decisions

- Delegate the invocation to a mailbox workflow with an injectable Gmail adapter. Bind `GMAIL_USERNAME` and `GMAIL_APP_PASSWORD` to typed configuration. Validate credentials at invocation time so application startup and health checks work offline.
- Use Jakarta Mail with Angus IMAPS on `imap.gmail.com:993`, TLS hostname verification, and finite connection and read timeouts. Open INBOX read-only, use a non-marking body fetch, and close folder and store on all paths without expunging. A Gmail raw UID search applies the exclusions directly and leaves label administration out of the reader.
- Use the query `in:inbox -label:shipment-email-processed -label:shipment-email-required-review` from the base design. Capture only matched UIDs and their internal dates before reading bodies. Process by date and UID in sequence.
- Walk MIME recursively and select plain text within an alternative when available. Convert HTML locally with the JDK's `javax.swing.text.html.parser.ParserDelegator` from `java.desktop`. Feed it the MIME-decoded text through a reader and collect body text with a parser callback. Add separators at paragraph boundaries and `<br>` elements, skip comments, scripts, and styles, and avoid resolving resource URLs. This requires no additional parser dependency. Skip attachment parts, inline images and attached messages. Apply the first-60-code-point limit to the resulting plain text and replace line breaks and other control characters with spaces for logging.
- Reuse `InvocationResult`. Report `COMPLETED` when the snapshot finishes without a per-message error and `PARTIAL_FAILURE` when message reads fail. Propagate a sanitized invocation error when the snapshot cannot be acquired. Keep diagnostics to categories, counts, and opaque UIDs apart from the explicitly requested test-inbox preview.

## Risks / Trade-offs

- A message still eligible at the next invocation will be previewed again because this reader does not apply labels.
- The preview is intentionally unredacted and can contain real mail content. Use the dedicated test inbox for manual runs and synthetic fixture bodies for automated runs.

## Migration Plan

Document the credential variables and expected invocation counts in README.md. No mailbox or data migration is needed. Live Gmail verification is a separate manual check with the test inbox.

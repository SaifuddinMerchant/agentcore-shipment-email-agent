# gmail-mailbox-reading Specification

## Purpose

Read eligible Gmail messages and preview their decoded bodies during an AgentCore invocation against a dedicated test inbox.

## Requirements

### Requirement: Read eligible Gmail messages
Each mailbox invocation SHALL take one snapshot of Gmail INBOX message UIDs, excluding messages carrying either shipment terminal label. It SHALL visit the snapshot in ascending internal receipt time, breaking ties by UID.

#### Scenario: Inbox contains eligible and excluded messages
- **WHEN** INBOX has read and unread messages, messages with either terminal label, and an unlabeled reply in a previously labeled thread
- **THEN** the invocation includes eligible read and unread messages and the unlabeled reply, excludes messages with either terminal label, and reads the included messages oldest first with UID as the tie breaker
- **AND** it preserves message read flags and applies any review label only to the affected message

### Requirement: Report mailbox invocation outcomes
The existing AgentCore invocation SHALL accept an empty JSON object and return matched, processed, review and failed counts. Matched SHALL count the snapshot. Processed and review SHALL count successful writes of their corresponding labels. Failed SHALL count unsuccessful label attempts.

#### Scenario: Empty snapshot
- **WHEN** no messages match
- **THEN** the invocation succeeds with all counts zero and makes no model call

#### Scenario: Individual message read fails
- **WHEN** one snapshotted message cannot be read and the review label succeeds
- **THEN** the invocation counts that message under review and continues with the remaining accessible messages

#### Scenario: Review label cannot be applied
- **WHEN** applying a review label fails for any reason
- **THEN** the invocation logs an error with the UID and error category, counts the message under failed, reports partial failure and continues with the remaining messages

#### Scenario: Processed label cannot be applied
- **WHEN** applying the processed label fails for any reason
- **THEN** the invocation logs an error with the UID and error category, counts the message under failed, reports partial failure and continues with the remaining messages

#### Scenario: Message is parsed successfully
- **WHEN** an eligible message is parsed successfully
- **THEN** the invocation submits it for processing and counts it only after the corresponding label succeeds
- **AND** a successfully labeled UNRELATED message counts under processed

#### Scenario: Mailbox access fails
- **WHEN** credentials are missing or the mailbox connection or search fails
- **THEN** the invocation fails with diagnostics that omit credentials and raw mail data

### Requirement: Deliver parsed email content
The mailbox SHALL deliver one parsed email at a time with UID, receipt time, subject, sender, readable body text and separate PDF and Word attachment lists. Supported attachments SHALL contain their decoded bytes and format.

#### Scenario: Message has nested alternatives and mixed attachment types
- **WHEN** a nested multipart message offers plain text and HTML and contains PDF, DOC, DOCX and other attachment types
- **THEN** the body uses the plain-text alternative and excludes attachment content
- **AND** the PDF list contains the PDF and the Word list contains the DOC and DOCX with distinct format values
- **AND** supported attachments contain the original decoded bytes and other attachment types are ignored

#### Scenario: Message has only an HTML body
- **WHEN** the body is HTML and contains links to remote resources
- **THEN** the application uses a built-in JDK HTML parser to produce readable text with word separation across paragraphs and line breaks
- **AND** it decodes supported HTML entities, omits markup, comments, scripts and styles, and fetches no remote resources

#### Scenario: Message has supported attachments and no text body
- **WHEN** the message has a supported attachment and no body text
- **THEN** the application delivers an empty body with the supported attachment

### Requirement: Label message read failures for review
When a snapshotted message cannot be read or parsed, including due to a temporary error, the application SHALL attempt to add `shipment-email-required-review` to that message by UID and preserve existing labels. If the label cannot be applied for any reason, the application SHALL log an error for the UID and continue with the remaining messages.

#### Scenario: A supported attachment cannot be decoded
- **WHEN** reading a supported attachment fails
- **THEN** the application adds the review label to the affected UID, omits the incomplete email from the handoff and continues to the next message

### Requirement: Label messages by processing outcome
The workflow SHALL add `shipment-email-processed` for PROCESSED and UNRELATED outcomes and `shipment-email-required-review` for REVIEW. It SHALL apply the label by UID to the individual message and preserve its existing labels and read flag.

#### Scenario: Mailbox contains a mix of outcomes
- **WHEN** three messages produce PROCESSED, UNRELATED and REVIEW respectively
- **THEN** the first two receive `shipment-email-processed` and the third receives `shipment-email-required-review`
- **AND** a subsequent invocation excludes all three after successful labeling

### Requirement: Log attachment counts safely
Mailbox diagnostics SHALL omit email bodies, addresses, attachment names and contents, raw model output, and shipment field values. The workflow SHALL report separate counts of supported PDF and Word attachments for parsed messages.

#### Scenario: Parsed email contains mixed attachments and private text
- **WHEN** a message contains a body, PDF, DOC, DOCX and ignored parts
- **THEN** mailbox diagnostics include a PDF count of one and a Word count of two and omit the body, addresses and attachment details

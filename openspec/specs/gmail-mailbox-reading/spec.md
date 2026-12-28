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

### Requirement: Log a bounded body preview
For each successfully parsed email, the application SHALL log a single-line preview of up to the first 60 Unicode code points of the readable body, without redaction, plus separate PDF and Word attachment counts. The preview SHALL flatten line breaks and control characters. The log SHALL omit attachment names and contents.

#### Scenario: Message has multiple body alternatives and an attachment
- **WHEN** a nested multipart message offers both plain text and HTML for the body and includes an attachment
- **THEN** the preview uses the plain text body and excludes attachment content

#### Scenario: Message has only an HTML body
- **WHEN** the body is HTML and contains links to remote resources
- **THEN** the application applies the preview limit to the readable text produced by the MIME reader
- **AND** the conversion fetches no remote resources

#### Scenario: Body preview length
- **WHEN** decoded bodies are shorter than and longer than 60 code points
- **THEN** each preview includes all available code points up to 60 and preserves supplementary characters without splitting them

#### Scenario: Parsed email contains mixed attachments and a long body
- **WHEN** an email has a body longer than 60 code points and contains PDF, DOC, DOCX and ignored parts
- **THEN** the log includes the first 60 code points without splitting supplementary characters
- **AND** it counts PDF separately and combines DOC and DOCX in the Word count, with ignored parts excluded

#### Scenario: Parsed email has a short body and no attachments
- **WHEN** an email has fewer than 60 body code points and no supported attachments
- **THEN** the log includes the available body preview and reports zero for both attachment counts

### Requirement: Report mailbox invocation outcomes
The existing AgentCore invocation SHALL accept an empty JSON object and return matched, processed, review and failed counts. Matched SHALL count the snapshot. Review SHALL count successful review labels and failed SHALL count unsuccessful label attempts. Processed SHALL remain zero until the workflow can confirm shipment outcomes and apply the processed label.

#### Scenario: Empty snapshot
- **WHEN** no messages match
- **THEN** the invocation succeeds with all counts zero

#### Scenario: Individual message read fails
- **WHEN** one snapshotted message cannot be read and the review label succeeds
- **THEN** the invocation counts that message under review and continues with the remaining accessible messages

#### Scenario: Review label cannot be applied
- **WHEN** applying a review label fails for any reason
- **THEN** the invocation logs an error with the UID and error category, counts the message under failed, reports partial failure and continues with the remaining messages

#### Scenario: Message is parsed successfully
- **WHEN** an eligible message is parsed successfully
- **THEN** the invocation delivers its content internally and leaves it eligible for future shipment processing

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

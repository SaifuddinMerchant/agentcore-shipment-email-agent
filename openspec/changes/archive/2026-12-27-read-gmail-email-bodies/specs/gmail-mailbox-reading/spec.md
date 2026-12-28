# Gmail mailbox reading

## Purpose

Read eligible Gmail messages and preview their decoded bodies during an AgentCore invocation against a dedicated test inbox.

## ADDED Requirements

### Requirement: Read eligible Gmail messages
Each mailbox invocation SHALL take one read-only snapshot of Gmail INBOX message UIDs, excluding messages carrying either shipment terminal label. It SHALL visit the snapshot in ascending internal receipt time, breaking ties by UID.

#### Scenario: Inbox contains eligible and excluded messages
- **WHEN** INBOX has read and unread messages, messages with either terminal label, and an unlabeled reply in a previously labeled thread
- **THEN** the invocation includes eligible read and unread messages and the unlabeled reply, excludes messages with either terminal label, and reads the included messages oldest first with UID as the tie breaker
- **AND** it leaves message flags and labels intact

### Requirement: Log a bounded body preview
For each successfully read message, the application SHALL derive readable text from the decoded MIME body and log a preview containing at most the first 60 Unicode code points, without redaction. It SHALL represent newline and control characters safely on one log line.

#### Scenario: Message has multiple body alternatives and an attachment
- **WHEN** a nested multipart message offers both plain text and HTML for the body and includes an attachment
- **THEN** the preview uses the plain text body and excludes attachment content

#### Scenario: Message has only an HTML body
- **WHEN** the body is HTML and contains links to remote resources
- **THEN** the application uses a built-in JDK HTML parser to convert the body to plain text before applying the 60-character preview limit
- **AND** the plain text preserves word separation across paragraphs and line breaks, decodes HTML entities supported by the parser, and omits markup, comments, scripts, and styles
- **AND** the conversion fetches no remote resources

#### Scenario: Body preview length
- **WHEN** decoded bodies are shorter than and longer than 60 code points
- **THEN** each preview includes all available code points up to 60 and preserves supplementary characters without splitting them

### Requirement: Report mailbox invocation outcomes
The existing AgentCore invocation SHALL accept an empty JSON object and return matched, processed, review, and failed counts. Processed SHALL count successfully handled previews and review SHALL remain zero in this iteration.

#### Scenario: Empty snapshot
- **WHEN** no messages match
- **THEN** the invocation succeeds with all counts zero and emits no body preview

#### Scenario: Individual message read fails
- **WHEN** one snapshotted message cannot be read and the remaining messages are accessible
- **THEN** the invocation counts that message as failed and continues previewing the rest

#### Scenario: Mailbox access fails
- **WHEN** credentials are missing or the mailbox connection or search fails
- **THEN** the invocation fails with diagnostics that omit credentials and raw mail data

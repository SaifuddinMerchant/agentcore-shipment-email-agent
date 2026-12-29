# Spec Delta

## ADDED Requirements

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

## MODIFIED Requirements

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

## REMOVED Requirements

### Requirement: Log a bounded body preview

**Reason**: Email text can contain private shipment and personal data. Repository rules prohibit logging message bodies.

**Migration**: Use the message UID, attachment counts and outcome to track processing.

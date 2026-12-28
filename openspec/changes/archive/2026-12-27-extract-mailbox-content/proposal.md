# Proposal

## Why

The mailbox currently previews email bodies. The shipment workflow needs each message's readable body and original document bytes for future Nova extraction, with a Gmail review label for messages that cannot be read.

## What Changes

- Deliver one parsed email at a time through `processEligibleMessages(...)`, including its readable body and separate PDF and Word attachment lists.
- Read PDF, DOC and DOCX attachments as decoded bytes. Ignore other attachment types and assume supported attachments are under 4 MB.
- Keep the 60-character body preview and add separate PDF and Word attachment counts. Apply `shipment-email-required-review` by UID when a message cannot be read, including temporary failures. Log label application failures as errors and continue with the remaining messages.
- Keep the AgentCore response as a summary of counts. Success labeling follows the shipment outcome described in the project design.

## Capabilities

### New Capabilities

### Modified Capabilities

- `gmail-mailbox-reading` covers parsed email delivery, Gmail review labeling and invocation counts.

## Impact

The change affects the mailbox service, MIME reader, Gmail client, internal message records, tests and README. Gmail access needs write capability for labels. Bedrock inference and shipment persistence are future changes.

# Proposal

## Why

The AgentCore mailbox invocation currently returns a placeholder. Reading and previewing Gmail messages lets the team verify mailbox access and MIME decoding with a dedicated test inbox before adding shipment extraction.

## What Changes

- Read one snapshot of eligible Gmail INBOX messages per invocation and visit them oldest first.
- Log up to the first 60 characters of each decoded body without redaction for the test inbox.
- Keep mailbox access read-only and verify the workflow with synthetic fixtures.
- Return invocation counts for the preview run.

## Capabilities

### New Capabilities

- `gmail-mailbox-reading` covers Gmail eligibility, body decoding, preview logging, and invocation outcomes.

### Modified Capabilities

## Impact

The change affects the existing AgentCore invocation handler, mailbox configuration, MIME handling, and offline tests. A live run uses Gmail IMAPS and environment-supplied credentials. Shipment extraction, document processing, Gmail label writes, and shipment persistence are outside this iteration.

# Proposal

## Why

Parsed emails reach the AgentCore workflow, but shipment evidence in their bodies and attachments has yet to be evaluated. Bedrock can extract a partial shipment update, invoke the local shipment tool, and classify the message for Gmail labeling.

## What Changes

- Send parsed email text and supported attachment bytes to Nova 2 Lite through Bedrock Converse, with a dedicated system prompt that treats all email content as untrusted evidence.
- Let Spring AI execute the model's local shipment upsert automatically. Keep argument validation at the tool boundary and use the model's final status for labeling.
- Label processed, unrelated, and review messages by Gmail UID and report the outcomes in the invocation summary.
- Replace the body preview with attachment counts and safe diagnostics.

## Capabilities

### New Capabilities

- `bedrock-shipment-processing` covers document input, automatic shipment tool calls, and final model statuses.

### Modified Capabilities

- `gmail-mailbox-reading` applies processing outcomes as message labels, updates invocation counts, and removes body logging.

## Impact

The change affects the AgentCore mailbox workflow, Spring AI Bedrock configuration, local shipment tool integration, Gmail labeling, and credential-free tests. The local tool acknowledges acceptance of the patch. Gateway integration and durable persistence are outside this change.

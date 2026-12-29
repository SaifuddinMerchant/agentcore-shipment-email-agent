# Proposal

## Why

The shipment update contract can be exercised before Bedrock extraction and AgentCore Gateway are wired. A local Java tool makes the request, acknowledgment, and logging behavior independently unit testable.

## What Changes

- Add a local `upsert_shipment` Java tool that accepts the typed shipment patch defined in the design, validates required input, logs a safe summary, and acknowledges the matching PRO number.
- Cover the tool directly with credential-free JUnit tests. Defer end-to-end verification until Bedrock extraction is integrated.

## Capabilities

### New Capabilities

- `shipment-upsert` covers the shipment update request and the local tool's acknowledgment, validation, and logging.

### Modified Capabilities

## Impact

Add Java request and result types, the tool boundary and local implementation, and unit tests. Mailbox processing, MIME parsing, and Runtime routes retain their current behavior.

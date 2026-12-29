# Tasks

## 1. Local shipment tool

- [x] 1.1 Define the typed shipment request, changes, and acknowledgment records and the `ShipmentToolClient` boundary. Implement the standalone local tool and unit test that a delivery-only patch succeeds and preserves the leading zeros in the returned PRO.
- [x] 1.2 Implement input rejection and summary logging. Unit test missing or blank PRO numbers, absent or effectively empty patches, and safe logs for a synthetic patch containing an address and instructions.
- [x] 1.3 Annotate the local operation with Spring AI `@Tool` and document its inputs in the tool schema. Give the tool the explicit name `upsert_shipment` and a model-facing description that explains how to submit a partial update and interpret the acceptance result. Unit test the generated tool definition for its name, description, and documented input schema without calling a model.

## 2. Verification

- [x] 2.1 Run `mvn test` in PowerShell and verify the shipment tool unit tests and existing offline suite pass without credentials.

## Workflow follow-up

- Exercise the end-to-end shipment flow after Bedrock extraction is integrated.

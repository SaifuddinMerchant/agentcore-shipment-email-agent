# Design

## Context

`MimeMessageReader` emits parsed email with decoded documents. `ShipmentEmailAgent` currently hands parsed email to an empty extraction consumer. The extraction and Gateway contracts in [DESIGN.md](../../../docs/DESIGN.md) put the shipment tool after extraction and validation.

## Goals / Non-Goals

Keep the local tool callable as a standalone Java component. Mailbox wiring, manual invocation surfaces, persistence, and end-to-end tests are outside this change.

## Decisions

- Use the Java `ShipmentToolClient` boundary anticipated by the project design. Its local implementation handles the logical `upsert_shipment` operation. A future Gateway adapter can use the same request and acknowledgment. A test-only stub would leave the local logging behavior without an implementation to exercise.
- Put the model-facing documentation on the concrete operation with Spring AI's `@Tool` annotation. Describe how to submit a partial shipment update and interpret the acceptance result. Describe `proNumber` as a required string that preserves leading zeros and `changes` as the supplied fields for the partial update. Keep tool registration off the Bedrock extraction call, as required by the project design.
- Use request and response records and a typed changes record. Keep the PRO number as a string, dates as `LocalDate`, weight as `BigDecimal`, and pallet count as an integer. Support shipper and consignee parties with optional name and address, external carrier, pickup and delivery dates and windows, weight and unit, pallet count, tracking numbers, and additional instructions. Retain stated time zones in window text and defensively copy list values. Typed input makes the supported fields explicit at compile time.
- Check that a nonblank PRO and at least one effective change are present. Treat null, blank text, empty lists, and parties with only absent fields as absent. Use explicit field names in the log so record formatting cannot emit submitted values. Return success with the matching PRO after the summary is logged.

## Risks / Trade-offs

- A local acceptance result could be mistaken for a persisted write. Exercise the component directly in unit tests and leave it disconnected from mailbox outcome and labeling decisions.

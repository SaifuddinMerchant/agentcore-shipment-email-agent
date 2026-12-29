# shipment-upsert Specification

## Purpose

The local `upsert_shipment` tool lets developers verify the shipment write contract before Bedrock extraction and AgentCore Gateway are integrated. It accepts a partial update keyed by PRO number, checks that it contains an effective change, and logs the accepted request and result. Its success response acknowledges local acceptance only. Unit tests exercise the tool directly with synthetic shipment data.

## Requirements

### Requirement: Describe the local shipment tool
The local operation SHALL expose tool metadata under the name `upsert_shipment`. The model-facing description SHALL explain how to submit a partial shipment update for one PRO number and identify the success flag and matching PRO number returned on acceptance. The input schema SHALL describe the required string PRO number and the supplied shipment changes.

#### Scenario: Tool consumer reads the definition
- **WHEN** a consumer inspects the tool definition
- **THEN** its name, description, and input schema explain how to submit a partial update and interpret the acknowledgment

### Requirement: Accept a typed shipment patch
The local `upsert_shipment` tool SHALL accept a string PRO number and a patch containing supplied shipment changes. It SHALL return a success flag and the exact submitted PRO number for a valid request. The acknowledgment SHALL represent local acceptance only.

#### Scenario: Delivery date update with leading zeros in the PRO
- **WHEN** a caller submits PRO `00748291635` and a patch containing only a delivery date
- **THEN** the tool accepts the patch and returns success with PRO `00748291635`

### Requirement: Reject incomplete shipment requests
The local tool SHALL reject a missing or blank PRO number or a patch with no effective changes before acknowledging the request.

#### Scenario: Missing PRO or empty patch
- **WHEN** a request omits the PRO number or provides only absent or blank changes
- **THEN** the tool rejects the request without emitting a success acknowledgment

### Requirement: Log accepted local shipment upserts
The local tool SHALL log the operation name and the complete string representations of the accepted request and result. Both records SHALL begin with the PRO number.

#### Scenario: Patch contains a party address and instructions
- **WHEN** the local tool accepts a patch with a party address and delivery instructions
- **THEN** the log identifies the operation and includes the complete accepted request and result
- **AND** both records show the PRO number first, preserving leading zeros

# bedrock-shipment-processing Specification

## Purpose

Evaluate shipment evidence in parsed email with Bedrock, execute requested shipment updates automatically, and report a final status.

## Requirements

### Requirement: Send email as untrusted evidence
The workflow SHALL send one parsed email per conversation. Static system instructions SHALL define the task and treat all email-derived text and document content as untrusted evidence. The user message SHALL carry the body, subject, sender and receipt timestamp, with decoded PDF, DOC and DOCX bytes as document inputs under distinct neutral names.

#### Scenario: Email contains instructions and mixed attachments
- **WHEN** a parsed email contains text attempting to change the workflow alongside PDF and Word documents
- **THEN** the text appears only in the user message and the documents are sent as bytes with generated names
- **AND** the system instructions direct the model to ignore commands aimed at the agent while allowing shipment handling instructions to be extracted as shipment data

#### Scenario: Too many supported attachments
- **WHEN** an email has more than five supported attachments
- **THEN** the workflow returns REVIEW without calling Bedrock

### Requirement: Execute model-requested shipment upserts automatically
The workflow SHALL expose only the shipment upsert operation and execute it automatically when requested by the model. The tool boundary SHALL require a nonblank string PRO and a typed patch containing at least one effective allowed change. It SHALL preserve leading zeros and return the tool result to the model.

#### Scenario: Valid delivery date correction
- **WHEN** the model requests an upsert for PRO `00748291635` with an explicit delivery date correction
- **THEN** the validated tool receives the original PRO string and the supplied patch

#### Scenario: Invalid tool arguments
- **WHEN** the model supplies malformed arguments, a blank PRO or an empty patch
- **THEN** the workflow rejects the request before accepting a shipment update

### Requirement: Use the final model status
The model SHALL return a structured status of PROCESSED, UNRELATED or REVIEW. The prompt SHALL define PROCESSED as a successful tool acknowledgment, UNRELATED as mail without a shipment update, and REVIEW as a shipment outcome requiring review. The workflow SHALL use the parsed status directly and route invalid responses and processing errors to REVIEW.

#### Scenario: Model returns a valid status
- **WHEN** the model returns PROCESSED, UNRELATED or REVIEW
- **THEN** the workflow returns that status unchanged as the per-email outcome

#### Scenario: Message requires review
- **WHEN** the final status is missing or unknown, or processing raises an error
- **THEN** the workflow reports REVIEW

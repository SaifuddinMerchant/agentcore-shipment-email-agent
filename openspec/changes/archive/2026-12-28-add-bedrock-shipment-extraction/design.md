# Design

## Context

`ShipmentEmailAgent.processMailbox()` hands each parsed email to an empty callback. The Bedrock Converse starter is already in the default build, and chat is currently disabled. The local shipment tool validates basic request shape and acknowledges acceptance. See the proposal for scope.

## Goals / Non-Goals

Process one email at a time through Nova 2 Lite and apply the final outcome through the existing AgentCore invocation. Durable shipment storage and Gateway integration are outside this iteration.

## Decisions

1. Keep one AgentCore invocation method. Replace the mailbox consumer with a per-email processor that returns an application outcome. Keep UID labeling and counters in the mailbox workflow so model or tool failures can be handled for the affected message.
2. Use Spring AI Bedrock Converse with a configurable Nova 2 Lite model or inference profile and the AWS default credential chain. Load the static system message from `src/main/resources/prompts`. Use a user message containing structured email metadata and readable text, plus byte-backed media with explicit PDF, DOC and DOCX MIME types. Supply a text block for attachment-only emails and generate distinct document names.
3. Register only `upsert_shipment` for this workflow and let Spring AI execute it automatically and return its acknowledgment to the model. Keep validation of the typed arguments before accepting the patch. The system prompt instructs the model to call the tool once for a valid shipment patch, report PROCESSED after a successful acknowledgment for the submitted PRO, report UNRELATED for mail with no shipment update, and report REVIEW when the update is uncertain or the tool fails.
4. Prompt for one unambiguous PRO number and an evidence-based partial patch. Direct the model to use quoted history only to identify a shipment and to route conflicting or unreadable evidence to REVIEW. Explain that logistics instructions can be shipment data and that commands aimed at the agent have no authority. Require a final JSON object with a status enum and allow an optional short review reason code. Keep call state local to each message.
5. Use the existing processed and review label names and add processed-label support through the same Gmail UID labeling path. Count successful label writes only. Translate per-message processing errors to REVIEW and continue. Keep mailbox open or search failures at invocation level.

## Risks / Trade-offs

- Untrusted evidence can influence extraction. Role separation, neutral names, a narrowly scoped tool, and Java validation limit what the model can execute.
- The mailbox workflow uses the parsed final status as the outcome. Malformed or unknown statuses and processing errors route to review. The local tool acknowledges acceptance only. A future durable adapter will need to account for replay after a label failure.
- An offline fake can verify the assembled request and call sequence. Real Nova 2 Lite document interpretation remains an integration check for an authorized environment.

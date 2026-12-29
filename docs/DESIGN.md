# Phase 1 design and implementation plan

## Objective

For each eligible Gmail message, extract shipment changes from the current email and inline documents, validate the proposed patch through the local shipment tool, and then apply the message outcome. Gmail holds the originals. A later Gateway integration will store shipment state in DynamoDB. Assume a dedicated inbox and globally unique PRO numbers. Send multiple distinct or ambiguous PRO numbers to review.

## Invocation and data flow

~~~mermaid
flowchart TD
    R[AgentCore Runtime] --> M[Search Gmail Inbox]
    M --> P[Parse next message]
    P --> N[Nova 2 Lite via Spring AI]
    N -->|Proposed patch| T[Validate and acknowledge local upsert]
    T -->|Tool result| N
    N -->|PROCESSED or UNRELATED| A[Label processed]
    N -->|REVIEW or processing error| B[Label required review]
    P -->|Message read fails or more than five documents| B
~~~

Use org.springaicommunity:spring-ai-agentcore-runtime-starter (BOM 2.4.1) with Spring MVC on port 8080. It registers GET /ping and POST /invocations. Keep a single synchronous @AgentCoreInvocation method on the ShipmentEmailAgent service and return InvocationResult. Full-context tests exercise both starter routes and check the empty and mixed mailbox summaries. Accept {} without action or maximum count. One invocation takes one snapshot of eligible message UIDs, loops sequentially, then returns counts. No internal scheduler, application-level email cap, ingestion Lambda or S3. A run interrupted by a runtime timeout leaves pending mail for the next run.

For deployment, configure EventBridge Scheduler with rate(5 minutes) as an adjustable default. Use the universal target below with a Scheduler execution role trusted by scheduler.amazonaws.com and allowed bedrock-agentcore:InvokeAgentRuntime on the runtime and its endpoints.

~~~
arn:aws:scheduler:::aws-sdk:bedrockagentcore:invokeAgentRuntime
~~~

~~~json
{
  "AgentRuntimeArn": "<runtime ARN>",
  "RuntimeSessionId": "shipment-poll-<aws.scheduler.execution-id>",
  "ContentType": "application/json",
  "Payload": "{}"
}
~~~

Test a one-time invocation in the target account before enabling recurrence. Use logs and Gmail labels to verify completion. Scheduler does not consume business results. Configure Runtime outbound connectivity to Gmail and AWS. Supply Gmail credentials only to the runtime via environment variables.

## Mailbox and MIME handling

1. Open imap.gmail.com on 993 with TLS using the app password. Open INBOX read/write. Create the two custom labels if absent. Search through the Gmail IMAP extension using the query below.
2. Fetch each matching UID and internal receipt date. Sort ascending by receipt date with UID as tie breaker. Read and unread messages qualify. Apply labels to individual messages, never the whole conversation. A new reply qualifies independently.
3. Assume messages have one logical body. Use Apache Commons Email to select the first eligible text/plain body, falling back to the first eligible HTML body, and convert HTML to readable text without fetching remote resources. Keep subject, sender, receipt time and current body. Mark quoted history separately. Ignore signature logos in the parsed output.
4. Hand off one parsed message at a time with its body, PDF attachments and Word attachments. Read PDF, DOC and DOCX parts as decoded bytes and retain their format. Ignore other attachment types. Assume each attachment is below 4 MB. Release bytes after the message. Close IMAP resources without expunging mail.

~~~
UID SEARCH X-GM-RAW "in:inbox -label:shipment-email-processed -label:shipment-email-required-review"
~~~

Use UID STORE with +X-GM-LABELS to preserve existing labels. Removing the terminal label makes a message eligible for replay.

## Extraction contract

Start one Spring AI ChatClient conversation per parsed email. Keep static system instructions in `src/main/resources/prompts`. Send subject, receipt timestamp, senders and readable body as user evidence, with decoded bytes and explicit MIME types for PDF, DOC and DOCX. Supply a text block for attachment-only mail. Generate distinct neutral names such as Document 1. Route messages with more than five supported documents to review before calling Converse.

Treat mail and documents as untrusted evidence. Use quoted history only to identify the shipment, preserve leading zeros, and extract only fields supplied or explicitly corrected. Treat shipment handling instructions as data and ignore commands aimed at the agent.

Spring AI automatically executes `upsert_shipment` and returns the acknowledgment to the model. The local adapter validates a nonblank string PRO and at least one effective field in the typed partial patch. It acknowledges local acceptance in process. The model returns a JSON status of PROCESSED after acknowledgment, UNRELATED for mail without an update, or REVIEW when the update is uncertain. The workflow uses that status directly. Invalid responses and processing failures go to review.

## Planned Gateway contract

Call the Gateway using a Spring AI MCP client with Streamable HTTP. Suggested deployment uses IAM authorization with SigV4 signing for service bedrock-agentcore on every MCP request. Configure a signing transport with runtime role credentials. An endpoint URL alone does not authenticate the client. Discover the actual target-prefixed tool name via tools/list and bind the logical upsert_shipment operation. Keep this call in Java.

Example follow-up request

~~~json
{
  "proNumber": "00748291635",
  "changes": {
    "deliveryDate": "2026-12-31",
    "additionalInstructions": ["Use dock 7"]
  }
}
~~~

Lambda validates a fixed allowlist and uses DynamoDB UpdateItem keyed by string proNumber. Create on first occurrence. Update supplied fields only, including nested party fields. Flatten party fields for storage to simplify partial updates. Omitted, blank and null values never clear existing data. Append new instructions. No implicit deletes. Return a success flag and matching PRO after the write. Check both MCP errors and the business result before labeling. No separate lookup is needed for explicit date changes.

## Outcomes

| Condition | Action |
| --- | --- |
| PROCESSED after local acceptance, or UNRELATED | shipment-email-processed |
| Ambiguous or missing shipment fields essential to the update, unreadable supported document, or more than five supported documents | shipment-email-required-review |
| Message read, model or local tool error, including temporary failures | Apply shipment-email-required-review to the affected message and continue if possible |
| Empty snapshot | Return zero counts without inference |

Return matched, processed, review and failed counts. Count a message as processed or in review only after its corresponding label succeeds. If applying a label fails for any reason, log the message UID and error category at error level, count the message as failed and continue with the remaining messages. A mailbox connection or search failure fails the invocation. Log the UID, separate PDF and Word attachment counts, the outcome, and any error category. Mailbox diagnostics omit raw mail, addresses, attachment details, raw model output and shipment values. The local upsert separately logs the full accepted request and result with the PRO first in both records.

## Implementation milestones and acceptance tests

1. **Offline workflow.** Test empty and mixed snapshots, oldest-first order, label failures and both AgentCore starter routes.
2. **Gmail.** Test synthetic MIME messages and capture the IMAP commands for UID-specific additive labels and both search exclusions. Verify the same behavior with a dedicated test mailbox during integration.
3. **Bedrock.** Use a fake model and mocked AWS SDK to test role separation, mixed document bytes, automatic tool execution, acknowledgments and final status handling. In an authorized environment, verify live document interpretation with synthetic PDF and DOCX evidence and an unreadable scan.
4. **Persistence.** Verify a first message creates PRO 00748291635 with shipper and delivery date. A second changes only delivery date. Assert one item, original shipper and new date. Simulate a temporary tool failure and verify the affected message receives shipment-email-required-review.
5. **Deployment.** Add a Linux ARM64 container and CDK TypeScript resources. Deploy the table, Lambda, Gateway target and Runtime first. Manually invoke with {} and verify labels, item contents and a second empty run. Enable the schedule last.

## Integration references

- [Gmail IMAP extensions](https://developers.google.com/workspace/gmail/imap/imap-extensions)
- [Scheduler to AgentCore example](https://builder.aws.com/content/3JFSvpuFac2q3oGJzdybB46V9CS/agents-for-humans-eventbridge-scheduler-to-agentcore)
- [Spring AI MCP client](https://docs.spring.io/spring-ai/reference/mcp/client/index.html)

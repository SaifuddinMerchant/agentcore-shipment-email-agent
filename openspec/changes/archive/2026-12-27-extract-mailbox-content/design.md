# Design

## Context

`MailboxService.previewInbox()` owns the inbox lifetime and orders the UID snapshot. `MimeBodyReader` selects body alternatives and converts HTML. The Gmail client opens INBOX read-only with IMAPS peek enabled.

## Goals / Non-Goals

Keep the existing AgentCore entry point and process a single message's content at a time. The project design places quoted-history separation and shipment outcome decisions in later workflow work. Preserve the readable body for that work.

## Decisions

- Rename the mailbox operation to `processEligibleMessages(...)`. Pass each parsed email synchronously to an internal consumer while the inbox is open. This bounds retained attachment data to one message when the consumer finishes before returning. The entry point continues returning `InvocationResult`.
- Rename the MIME reader to `MimeMessageReader` and reuse its plain-text preference and HTML conversion. Walk nested MIME parts, honoring the selected body alternative and collecting supported documents. Include inline PDF and Word parts. Use the declared MIME type and fall back to the file extension for missing or generic types. Ignore other types without decoding their payloads.
- Use internal records for parsed email and document data. Return immutable lists and copy document bytes across ownership boundaries. Keep PDF, DOC and DOCX distinguishable so the future Bedrock adapter can construct the correct media formats and assign neutral names. The adapter owns request count limits. The mailbox reads decoded streams under the agreed attachment size assumption.
- Open INBOX read/write and retain peek. Ensure the review label exists when needed and add it through Gmail's UID-based `+X-GM-LABELS` operation. Handle provisioning and update errors as per-message label failures. A successful read remains eligible until shipment processing can apply the processed label. A temporary message read failure uses the same review path as a permanent one.
- Count successful review writes under review. For any label application failure, log the UID and error category at error level, count the message under failed and continue through the snapshot. Return partial failure when a label could not be applied.
- Reuse the existing single-line body preview with its 60-code-point limit. Add the size of each parsed attachment list to the same log event. Keep document names and contents out of the logs.

## Risks / Trade-offs

- Review labels exclude temporary read failures from subsequent polls. Removing the label makes the message eligible for replay.
- Successful reads can recur during this milestone because they still await shipment processing.
- Attachments consume heap while their message is being processed. Keep the handoff synchronous and discard the per-message bytes after use.

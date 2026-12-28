# Tasks

## 1. Parsed MIME content

- [x] 1.1 Introduce parsed email and attachment records and update the MIME reader to return text and decoded documents. Verify byte fidelity and format for PDF, DOC and DOCX with synthetic messages, including inline parts, generic MIME types, ignored attachments and an attachment-only email. Retain tests for plain-text preference and HTML fallback.

## 2. Gmail review labels

- [x] 2.1 Add review-label provisioning and UID-based label updates to the Gmail mailbox client. Verify with offline client tests that the label operation preserves existing labels, targets only the specified UID and retains peek and both exclusion labels.

## 3. Mailbox workflow and runtime

- [x] 3.1 Replace `previewInbox()` with `processEligibleMessages(...)` and wire the synchronous parsed-email handoff. Verify receipt order with UID tie breaks, continued processing after read and label failures, and review and failed counts. Assert error-level logging for label failures and a single-line 60-code-point body preview with separate PDF and Word counts for successful reads.
- [x] 3.2 Update the AgentCore invocation and README for the new review and count behavior. Verify the starter's health and invocation routes with the full context and an offline mailbox double, including an empty inbox and a run with a review outcome.
- [x] 3.3 Run `mvn test` in PowerShell and report the results and any untested live integrations.

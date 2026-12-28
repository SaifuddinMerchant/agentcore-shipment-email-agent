# Tasks

## 1. Gmail adapter

- [x] 1.1 Add typed Gmail credentials and a read-only Angus IMAPS mailbox adapter behind an injectable boundary. Verify the two label exclusions, UID snapshot, timestamps, resource cleanup and missing-credential handling with fake IMAP responses or an offline protocol test double.
- [x] 1.2 Decode MIME bodies and use the JDK's `ParserDelegator` to convert HTML to plain text before preview truncation. Verify synthetic fixtures for nested alternatives, character and entity decoding, paragraph and line-break spacing, omitted markup, scripts and styles, and ignored attachments or inline images.

## 2. Invocation and preview

- [x] 2.1 Implement oldest-first traversal and capped unredacted previews. Verify ordering and UID ties, a 12-message snapshot, short and long bodies, Unicode boundaries, one-line logs and continuation after a message read failure using synthetic content.
- [x] 2.2 Wire the workflow through the existing AgentCore handler and document credential setup, status counts and repeated previews in README.md. Verify both auto-configured routes in the full Spring context with an offline mailbox double, including empty and nonempty invocation summaries.

## 3. Integration verification

- [x] 3.1 Run `mvn test` in PowerShell without Gmail or AWS credentials and report the result and any live integration left untested.

# Tasks

## 1. Bedrock request

- [x] 1.1 Enable the existing Converse starter for Nova 2 Lite with configurable AWS region and model ID, use the default credential provider chain, and document the settings in README.md. Verify application contexts start with a fake model and no credentials.
- [x] 1.2 Add the static system prompt and map parsed mail to the user message with neutral document names and byte-backed inputs. Verify with synthetic requests containing embedded commands, mixed document formats and attachments without a body. Verify six supported attachments route to review without inference.

## 2. Tool execution and status

- [x] 2.1 Register the local upsert as the only automatically executed tool and retain validation at the tool boundary. Verify leading zeros survive, a valid request reaches the tool automatically, the acknowledgment returns to the model, and invalid arguments are rejected.
- [x] 2.2 Parse PROCESSED, UNRELATED and REVIEW from the final model response and use the enum as the outcome. Test all three statuses, malformed output, and processing errors with offline doubles.

## 3. Gmail outcome and invocation

- [x] 3.1 Wire the processor into the existing AgentCore invocation and map outcomes to per-UID labels. Replace body previews with safe diagnostics and counts. Test mixed outcomes, failed labels, continued processing and absence of message content in logs.
- [x] 3.2 Update README.md and docs/DESIGN.md to describe the implemented workflow, local acceptance and label counts. Verify the documentation agrees with the full-context tests for both starter routes.
- [x] 3.3 Run `mvn test` in PowerShell with offline doubles. Report live Bedrock and Gmail integration coverage separately.

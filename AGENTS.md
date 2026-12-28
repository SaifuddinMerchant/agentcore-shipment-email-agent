# Engineering instructions

Build the shipment email POC in small, independently testable changes. Read README.md for setup and DESIGN.md for behavior and acceptance criteria. Preserve the scope of the requested feature.

## Stack and boundaries

- Use Java 25 without preview features, Spring Boot 4.1.x, Spring AI 2.0.x, Maven and JUnit Jupiter. Keep versions managed by the Boot parent and Spring AI BOM.
- Use Jakarta Mail with Angus IMAPS, Bedrock Converse with Nova 2 Lite, Spring AI MCP client over Streamable HTTP and AgentCore Runtime HTTP. Keep shipment persistence behind AgentCore Gateway. The agent has no DynamoDB client.
- Start with a single Maven application. Keep future CDK TypeScript infrastructure and the shipment Lambda outside the agent source tree. No internal scheduler, S3 staging, memory, vector store or document parsers.

## Runtime entry point

Use the Spring AI Community AgentCore Runtime starter in the default build. Keep exactly one @AgentCoreInvocation on ShipmentEmailAgent.processMailbox(). The starter handles HTTP routing and health. Keep the handler thin and test both auto-configured routes with the full context.

## Java conventions

Prefer well-known, maintained libraries and standard library APIs over custom code where they meet the project requirements.

Under com.example.shipment, group classes by function.

| Package | Responsibility |
| --- | --- |
| controller | Only project-specific endpoints if needed. Never map /ping or /invocations manually. |
| service | Mailbox workflow, MIME parsing, extraction, validation and update decisions |
| dto | Records for emails, attachments, model output, patches and results |
| client | Gmail, Bedrock and Gateway adapters |
| config | Typed configuration, authentication and client wiring |
| exception | Exceptions with distinct handling, only when needed |

Prefer records for data carriers. Keep PRO numbers as strings. Use LocalDate for dates, Instant for receipt timestamps and BigDecimal for weights. Copy mutable collections where ownership changes. Never log entire records containing personal data. Use conventional classes for services. Use Lombok selectively for @RequiredArgsConstructor and @Slf4j. Avoid @Data, field injection and redundant builders. Use constructor injection and explicit business methods. Introduce interfaces at external boundaries when useful for testing. Create packages as needed.

## Delivery

- Keep prompts under src/main/resources/prompts. Keep untrusted mail outside system instructions. Use generated document names. Validate model output before calling any write tool.
- Keep credentials in environment variables and AWS credentials in the default provider chain. Commit synthetic fixtures only. Never print credentials, bodies, addresses or attachment contents.
- Run `mvn test` in PowerShell. Once Spring AI imports are added, move the profile dependencies into the main build and provide offline test doubles for external clients. Preserve a credential-free test run.
- Add tests for the behavior changed. Do not deploy, touch a real mailbox or use paid inference during routine tests. Report commands run and any untested integrations.

# Shipment Email Agent

The Shipment Email Agent is designed to turn Gmail messages into shipment records. When a carrier sends a bill of lading and later revises the delivery window, both messages update the same DynamoDB record using the PRO number. Ambiguous messages are flagged for review in Gmail.

The Spring Boot application uses Spring AI Community AgentCore Runtime to expose health and mailbox invocation endpoints. The current iteration parses eligible Gmail messages and their PDF, DOC and DOCX attachments, and labels unreadable messages for review. See [DESIGN.md](DESIGN.md) for the planned shipment workflow.

## Run locally on Windows

Install JDK 25 and set `JAVA_HOME` to its installation directory. Install Apache Maven and make sure `mvn` is on your `PATH`. Run tests from the repository root in PowerShell. Tests use synthetic messages and require no Gmail or AWS credentials.

~~~powershell
mvn test
~~~

For a manual run, set `GMAIL_USERNAME` to the dedicated test account's Gmail address and `GMAIL_APP_PASSWORD` to that account's Gmail app password in the environment of the application process. Start the application from that environment.

~~~powershell
mvn spring-boot:run
~~~

With the application running, open a second PowerShell terminal and check both endpoints.

~~~powershell
Invoke-RestMethod http://localhost:8080/ping
Invoke-RestMethod http://localhost:8080/invocations -Method Post -ContentType 'application/json' -Body '{}'
~~~

The health endpoint works without Gmail credentials. Each mailbox invocation opens INBOX read/write for labeling and uses peek to preserve read flags. It takes one snapshot of eligible message UIDs and reads them oldest first, breaking receipt-time ties by UID. Messages carrying either `shipment-email-processed` or `shipment-email-required-review` are excluded.

Each parsed email is handed off internally with its readable body and decoded documents. The log includes a single-line unredacted preview of up to 60 Unicode code points and separate PDF and Word counts. HTML bodies are converted to plain text before clipping. Successfully read messages remain eligible for future shipment processing and can appear in subsequent invocations.

A message read or parse failure triggers an attempt to add `shipment-email-required-review` to that message. Remove the label to make the message eligible again. The response reports `matched` for the snapshot size, `review` for successful review labels and `failed` for review label failures. `processed` stays at zero until shipment processing can confirm outcomes. `COMPLETED` includes empty snapshots and runs where all attempted review labels succeeded. `PARTIAL_FAILURE` indicates at least one failed review label attempt. The invocation fails if credentials are missing or the mailbox cannot be opened or searched. Press Ctrl+C in the first terminal to stop the application.

To run from IntelliJ IDEA, open `pom.xml` as a project, set the project SDK and Maven runner to JDK 25, and enable annotation processing for Lombok.

## References

- [Spring AI Community AgentCore Runtime](https://github.com/spring-ai-community/spring-ai-agentcore/tree/main/spring-ai-agentcore-runtime-starter)
- [Spring AI dependency management](https://docs.spring.io/spring-ai/reference/2.0/getting-started.html)
- [Spring AI Bedrock Converse](https://docs.spring.io/spring-ai/reference/2.0/api/chat/bedrock-converse.html)
- [Nova document understanding](https://docs.aws.amazon.com/nova/latest/nova2-userguide/using-multimodal-models.html)

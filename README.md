# Shipment Email Agent

The Shipment Email Agent reads eligible Gmail messages and uses Nova 2 Lite through Bedrock Converse to extract shipment changes. Spring AI executes the local shipment upsert tool when the model requests it. The tool validates and acknowledges the patch in process. See [the design](docs/DESIGN.md) for the workflow and planned Gateway persistence.

## Run locally on Windows

Install JDK 25 and set `JAVA_HOME` to its installation directory. Install Apache Maven and make sure `mvn` is on your `PATH`. Run tests from the repository root in PowerShell. Tests use synthetic messages and require no Gmail or AWS credentials.

~~~powershell
mvn test
~~~

Bedrock Converse uses the AWS default credential provider chain. Set `AWS_REGION` to override `us-east-1` and `BEDROCK_MODEL_ID` to override the Nova 2 Lite inference profile `us.amazon.nova-2-lite-v1:0`.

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

For each parsed message, the model receives the email evidence and decoded PDF, DOC and DOCX documents under generated names. Messages with more than five supported documents go to review before inference. The application logs UIDs, PDF and Word attachment counts, outcomes and error categories. The local upsert logs the full accepted shipment request and result, including the PRO and supplied field values.

The workflow applies `shipment-email-processed` for PROCESSED and UNRELATED and `shipment-email-required-review` for REVIEW. Read, parse, inference, tool and invalid response failures also go to review. Existing labels and read flags are preserved. Remove the outcome label to make that message eligible again.

The response reports `matched` for the snapshot size, `processed` and `review` for successful writes of their respective labels, and `failed` for unsuccessful label attempts. A failed label results in `PARTIAL_FAILURE` and later messages still run. An empty inbox returns `COMPLETED` with four zero counts and makes no model call. Missing Gmail credentials and failures to open or search the mailbox fail the invocation. Press Ctrl+C in the first terminal to stop the application.

To run from IntelliJ IDEA, open `pom.xml` as a project, set the project SDK and Maven runner to JDK 25, and enable annotation processing for Lombok.

## References

- [Spring AI Community AgentCore Runtime](https://github.com/spring-ai-community/spring-ai-agentcore/tree/main/spring-ai-agentcore-runtime-starter)
- [Spring AI dependency management](https://docs.spring.io/spring-ai/reference/2.0/getting-started.html)
- [Spring AI Bedrock Converse](https://docs.spring.io/spring-ai/reference/2.0/api/chat/bedrock-converse.html)
- [Nova document understanding](https://docs.aws.amazon.com/nova/latest/nova2-userguide/using-multimodal-models.html)

package com.example.shipment.client;

import com.example.shipment.dto.EmailAttachment;
import com.example.shipment.dto.ParsedEmail;
import com.example.shipment.dto.ShipmentOutcome;
import com.example.shipment.dto.ShipmentUpsertRequest;
import com.example.shipment.dto.ShipmentUpsertResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.content.Media;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.util.json.schema.JsonSchemaGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

@Component
@Slf4j
public class BedrockShipmentProcessor {
    private static final int MAX_DOCUMENTS = 5;
    private static final String UPSERT_TOOL = "upsert_shipment";

    private final ChatClient chat;
    private final JsonMapper json;

    public BedrockShipmentProcessor(ChatClient.Builder builder, JsonMapper mapper, ShipmentToolClient shipmentTool,
            @Value("classpath:prompts/shipment-extraction.txt") Resource systemPrompt) {
        this.json = mapper.rebuild()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS, DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
        var toolManager = DefaultToolCallingManager.builder()
            .resolutionFallbackEnabled(false)
            .maxTotalToolCalls(1)
            .toolExecutionExceptionProcessor(DefaultToolExecutionExceptionProcessor.builder().alwaysThrow(true).build())
            .build();
        var upsert = FunctionToolCallback.builder(UPSERT_TOOL,
                (JsonNode arguments) -> upsertShipment(shipmentTool, arguments))
            .description("Submit an evidence-based partial patch for one shipment. Preserve leading zeros in the PRO.")
            .inputType(JsonNode.class)
            .inputSchema(JsonSchemaGenerator.generateForType(ShipmentUpsertRequest.class))
            .build();
        this.chat = builder.defaultSystem(systemPrompt)
            .defaultTools(upsert)
            .defaultAdvisors(ToolCallingAdvisor.builder()
                .toolCallingManager(toolManager)
                .toolExecutionEligibilityChecker(BedrockShipmentProcessor::validateToolCalls)
                .build())
            .build();
    }

    public ShipmentOutcome process(ParsedEmail email) {
        if (email.pdfAttachments().size() + email.wordAttachments().size() > MAX_DOCUMENTS) {
            log.info("Gmail shipment processing skipped for UID {} (too many documents)", email.uid());
            return ShipmentOutcome.REVIEW;
        }

        try {
            String response = chat.prompt().messages(userMessage(email)).call().content();
            var status = json.readTree(response).path("status");
            if (!status.isString()) {
                return ShipmentOutcome.REVIEW;
            }
            return ShipmentOutcome.valueOf(status.asString());
        } catch (RuntimeException failure) {
            log.warn("Gmail shipment processing failed for UID {} ({})", email.uid(), failure.getClass().getSimpleName());
            return ShipmentOutcome.REVIEW;
        }
    }

    private static boolean validateToolCalls(ChatResponse response) {
        if (response == null || !response.hasToolCalls()) {
            return false;
        }
        var calls = response.getResults().stream()
            .flatMap(result -> result.getOutput().getToolCalls().stream()).toList();
        if (calls.size() != 1 || !UPSERT_TOOL.equals(calls.getFirst().name())) {
            throw new IllegalArgumentException("Expected a single shipment upsert tool call");
        }
        return true;
    }

    private ShipmentUpsertResult upsertShipment(ShipmentToolClient shipmentTool, JsonNode arguments) {
        if (!arguments.path("proNumber").isString() || !arguments.path("changes").isObject()) {
            throw new IllegalArgumentException("Expected a string PRO number and an object patch");
        }
        ShipmentUpsertRequest request;
        try {
            request = json.treeToValue(arguments, ShipmentUpsertRequest.class);
        } catch (RuntimeException invalidArguments) {
            throw new IllegalArgumentException("Invalid shipment patch");
        }
        return shipmentTool.upsertShipment(request);
    }

    private UserMessage userMessage(ParsedEmail email) {
        var attachments = Stream.concat(email.pdfAttachments().stream(), email.wordAttachments().stream()).toList();
        var media = new Media[attachments.size()];
        for (int i = 0; i < attachments.size(); i++) {
            media[i] = document(attachments.get(i), i + 1);
        }
        String evidence = json.writeValueAsString(Map.of(
            "subject", Objects.toString(email.subject(), ""),
            "senders", email.senders(),
            "receivedAt", email.receivedAt().toString(),
            "body", Objects.toString(email.body(), "")));
        return UserMessage.builder().text(evidence).media(media).build();
    }

    private Media document(EmailAttachment attachment, int number) {
        var mimeType = switch (attachment.format()) {
            case PDF -> Media.Format.DOC_PDF;
            case DOC -> Media.Format.DOC_DOC;
            case DOCX -> Media.Format.DOC_DOCX;
        };
        return Media.builder().mimeType(mimeType).data(attachment.bytes()).name("Document " + number).build();
    }
}

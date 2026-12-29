package com.example.shipment;

import com.example.shipment.client.MailboxClient;
import com.example.shipment.dto.MailboxMessage;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.Properties;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.ai.model.chat=none")
class AgentCoreRuntimeTests {
    @MockitoBean
    private MailboxClient mailbox;

    @MockitoBean
    private ChatModel model;

    @Test
    void starterRoutesHealthAndEmptyMailbox(@Autowired WebApplicationContext context) throws Exception {
        var inbox = mock(MailboxClient.Inbox.class);
        when(mailbox.open()).thenReturn(inbox);
        when(inbox.snapshot()).thenReturn(List.of());

        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        mvc.perform(get("/ping"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").isNotEmpty());
        mvc.perform(post("/invocations").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.matched").value(0))
            .andExpect(jsonPath("$.processed").value(0))
            .andExpect(jsonPath("$.review").value(0))
            .andExpect(jsonPath("$.failed").value(0));
        verifyNoInteractions(model);
        verify(inbox).close();
    }

    @Test
    void starterReturnsCountsForAReadMessageAndAReview(@Autowired WebApplicationContext context) throws Exception {
        var inbox = mock(MailboxClient.Inbox.class);
        var message = new MimeMessage(Session.getInstance(new Properties()));
        message.setText("Synthetic test inbox body", "UTF-8");
        when(mailbox.open()).thenReturn(inbox);
        when(inbox.snapshot()).thenReturn(List.of(
            new MailboxMessage(1, Instant.EPOCH), new MailboxMessage(2, Instant.EPOCH)));
        when(inbox.read(1)).thenReturn(message);
        when(model.getOptions()).thenReturn(BedrockChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(
            List.of(new Generation(new AssistantMessage("{\"status\":\"UNRELATED\"}")))));
        when(inbox.read(2)).thenThrow(new MessagingException("Synthetic read failure"));

        MockMvcBuilders.webAppContextSetup(context).build()
            .perform(post("/invocations").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.matched").value(2))
            .andExpect(jsonPath("$.processed").value(1))
            .andExpect(jsonPath("$.review").value(1))
            .andExpect(jsonPath("$.failed").value(0));
        verify(inbox).labelProcessed(1);
        verify(inbox).labelForReview(2);
        verify(inbox).close();
    }
}

package com.example.shipment.service;

import com.example.shipment.client.BedrockShipmentProcessor;
import com.example.shipment.dto.InvocationResult;
import lombok.RequiredArgsConstructor;
import org.springaicommunity.agentcore.annotation.AgentCoreInvocation;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ShipmentEmailAgent {
    private final MailboxService mailbox;
    private final BedrockShipmentProcessor processor;

    @AgentCoreInvocation
    public InvocationResult processMailbox() {
        return mailbox.processEligibleMessages(processor::process);
    }
}

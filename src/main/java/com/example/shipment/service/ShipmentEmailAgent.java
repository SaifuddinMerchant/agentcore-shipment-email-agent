package com.example.shipment.service;

import com.example.shipment.dto.InvocationResult;
import lombok.RequiredArgsConstructor;
import org.springaicommunity.agentcore.annotation.AgentCoreInvocation;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ShipmentEmailAgent {
    private final MailboxService mailbox;

    @AgentCoreInvocation
    public InvocationResult processMailbox() {
        return mailbox.processEligibleMessages(email -> {
            // Shipment extraction will consume the parsed email in a later change.
        });
    }
}

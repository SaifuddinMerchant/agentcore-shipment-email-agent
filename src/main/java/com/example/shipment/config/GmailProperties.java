package com.example.shipment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("shipment.gmail")
public record GmailProperties(String username, String appPassword) {
    @Override
    public String toString() {
        return "GmailProperties[credentials omitted]";
    }
}

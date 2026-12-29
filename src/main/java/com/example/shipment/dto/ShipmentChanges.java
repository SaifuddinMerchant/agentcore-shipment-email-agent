package com.example.shipment.dto;

import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.util.StringUtils.hasText;

public record ShipmentChanges(
    Party shipper,
    Party consignee,
    String externalCarrier,
    LocalDate pickupDate,
    String pickupWindow,
    LocalDate deliveryDate,
    String deliveryWindow,
    BigDecimal weight,
    String weightUnit,
    Integer palletCount,
    List<String> trackingNumbers,
    List<String> additionalInstructions
) {
    public ShipmentChanges {
        trackingNumbers = copy(trackingNumbers);
        additionalInstructions = copy(additionalInstructions);
    }

    public boolean hasEffectiveChange() {
        return hasParty(shipper())
            || hasParty(consignee())
            || hasText(externalCarrier())
            || pickupDate() != null
            || hasText(pickupWindow())
            || deliveryDate() != null
            || hasText(deliveryWindow())
            || weight() != null
            || hasText(weightUnit())
            || palletCount() != null
            || hasTextEntry(trackingNumbers())
            || hasTextEntry(additionalInstructions());
    }

    private static boolean hasParty(ShipmentChanges.Party party) {
        return party != null && (hasText(party.name()) || hasText(party.address()));
    }

    private static boolean hasTextEntry(List<String> entries) {
        return entries != null && entries.stream().anyMatch(StringUtils::hasText);
    }

    private static List<String> copy(List<String> values) {
        return values == null ? null : List.copyOf(values);
    }

    public record Party(String name, String address) {}
}

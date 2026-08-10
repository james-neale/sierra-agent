package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.util.List;
import java.util.Objects;

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record OrderSummary(
        String orderNumber,
        String status,
        List<String> productSkus,
        String trackingNumber,
        String trackingUrl) {

    public OrderSummary {
        Objects.requireNonNull(orderNumber, "orderNumber");
        Objects.requireNonNull(status, "status");
        productSkus = List.copyOf(productSkus);
    }
}

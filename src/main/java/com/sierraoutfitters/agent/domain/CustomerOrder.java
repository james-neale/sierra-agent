package com.sierraoutfitters.agent.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record CustomerOrder(
        @JsonProperty("CustomerName") String customerName,
        @JsonProperty("Email") String email,
        @JsonProperty("OrderNumber") String orderNumber,
        @JsonProperty("ProductsOrdered") List<String> productSkus,
        @JsonProperty("Status") String status,
        @JsonProperty("TrackingNumber") String trackingNumber
) {
    public CustomerOrder {
        productSkus = List.copyOf(productSkus);
    }
}

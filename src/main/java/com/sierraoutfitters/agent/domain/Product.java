package com.sierraoutfitters.agent.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record Product(
        @JsonProperty("ProductName") String name,
        @JsonProperty("SKU") String sku,
        @JsonProperty("Inventory") int inventory,
        @JsonProperty("Description") String description,
        @JsonProperty("Tags") List<String> tags
) {
    public Product {
        tags = List.copyOf(tags);
    }
}

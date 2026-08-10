package com.sierraoutfitters.agent.tools;

import java.util.List;
import java.util.Objects;

public record ProductMatch(
        String sku, String name, int inventory, String description, List<String> tags) {
    public ProductMatch {
        Objects.requireNonNull(sku, "sku");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        tags = List.copyOf(tags);
    }
}

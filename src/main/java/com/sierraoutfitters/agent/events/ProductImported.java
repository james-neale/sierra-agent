package com.sierraoutfitters.agent.events;

import com.sierraoutfitters.agent.domain.Product;

import java.util.Objects;

public record ProductImported(Product product) implements WorldEvent {
    public ProductImported {
        Objects.requireNonNull(product, "product");
    }
}

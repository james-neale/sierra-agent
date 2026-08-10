package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProductSearchResult(String query, List<ProductMatch> products, String message)
        implements ToolResult {
    public ProductSearchResult {
        Objects.requireNonNull(query, "query");
        products = List.copyOf(products);
    }

    public static ProductSearchResult found(String query, List<ProductMatch> products) {
        return new ProductSearchResult(query, products, null);
    }

    public static ProductSearchResult empty(String query) {
        return new ProductSearchResult(
                query, List.of(), "No in-stock catalog products matched the query.");
    }
}

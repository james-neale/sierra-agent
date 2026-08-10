package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderLookupResult(boolean matched, OrderSummary order, String message)
        implements ToolResult {

    public OrderLookupResult {
        if (matched) {
            Objects.requireNonNull(order, "A matched lookup requires an order");
        } else {
            Objects.requireNonNull(message, "An unmatched lookup requires a message");
        }
    }

    public static OrderLookupResult matched(OrderSummary order) {
        return new OrderLookupResult(true, order, null);
    }

    public static OrderLookupResult notFound() {
        return new OrderLookupResult(
                false, null, "That order was not found for the selected customer.");
    }

    @Override
    public List<OrderSummary> orderSummaries() {
        return matched ? List.of(order) : List.of();
    }
}

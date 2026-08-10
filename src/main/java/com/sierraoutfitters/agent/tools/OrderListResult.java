package com.sierraoutfitters.agent.tools;

import java.util.List;

public record OrderListResult(int count, List<OrderSummary> orders) implements ToolResult {
    public OrderListResult {
        orders = List.copyOf(orders);
        if (count != orders.size()) {
            throw new IllegalArgumentException("count must equal the number of orders");
        }
    }

    public OrderListResult(List<OrderSummary> orders) {
        this(orders.size(), orders);
    }

    @Override
    public List<OrderSummary> orderSummaries() {
        return orders;
    }
}

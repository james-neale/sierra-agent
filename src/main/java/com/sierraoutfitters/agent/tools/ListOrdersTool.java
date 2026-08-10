package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.world.WorldState;

import java.util.List;

public final class ListOrdersTool implements AgentTool {
    private final WorldState world;
    private final ObjectMapper json;
    private final CustomerSession customer;

    public ListOrdersTool(WorldState world, ObjectMapper json, CustomerSession customer) {
        this.world = world;
        this.json = json;
        this.customer = customer;
    }

    @Override
    public String name() {
        return "list_orders";
    }

    @Override
    public String description() {
        return "List every order belonging to the customer selected by the host application. "
                + "The current customer identity is applied internally and cannot be overridden.";
    }

    @Override
    public ObjectNode parameters() {
        ObjectNode schema = json.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties");
        schema.putArray("required");
        schema.put("additionalProperties", false);
        return schema;
    }

    @Override
    public OrderListResult execute(JsonNode arguments) {
        List<OrderSummary> matchingOrders = world.ordersByNumber().values().stream()
                .filter(order -> order.email().equalsIgnoreCase(customer.email()))
                .map(OrderToolSupport::summary)
                .toList();
        return new OrderListResult(matchingOrders);
    }
}

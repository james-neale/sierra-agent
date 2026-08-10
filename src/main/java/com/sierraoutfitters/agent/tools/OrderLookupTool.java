package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.domain.CustomerOrder;
import com.sierraoutfitters.agent.world.WorldState;

import java.util.Locale;

public final class OrderLookupTool implements AgentTool {
    private final WorldState world;
    private final ObjectMapper json;
    private final CustomerSession customer;

    public OrderLookupTool(
            WorldState world, ObjectMapper json, CustomerSession customer) {
        this.world = world;
        this.json = json;
        this.customer = customer;
    }

    @Override
    public String name() {
        return "lookup_order";
    }

    @Override
    public String description() {
        return "Look up an order number belonging to the customer selected by the host application. "
                + "The current customer identity is applied internally and cannot be overridden.";
    }

    @Override
    public ObjectNode parameters() {
        ObjectNode schema = json.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject("order_number")
                .put("type", "string")
                .put("description", "The customer-supplied order number, such as #W002.");
        schema.putArray("required").add("order_number");
        schema.put("additionalProperties", false);
        return schema;
    }

    @Override
    public OrderLookupResult execute(JsonNode arguments) {
        String orderNumber = normalizeOrderNumber(arguments.path("order_number").asText(""));
        CustomerOrder order = world.ordersByNumber().get(orderNumber);

        if (order == null || !order.email().equalsIgnoreCase(customer.email())) {
            return OrderLookupResult.notFound();
        }
        return OrderLookupResult.matched(OrderToolSupport.summary(order));
    }

    private static String normalizeOrderNumber(String orderNumber) {
        String normalized = orderNumber.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("#") ? normalized : "#" + normalized;
    }
}

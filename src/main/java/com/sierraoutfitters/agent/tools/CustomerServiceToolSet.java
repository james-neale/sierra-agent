package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.world.WorldState;

import java.util.List;
import java.time.Instant;

public final class CustomerServiceToolSet {
    private CustomerServiceToolSet() {}

    public static List<AgentTool> create(
            WorldState world, ObjectMapper json, CustomerSession customer) {
        return create(world, json, customer, Instant.now());
    }

    public static List<AgentTool> create(
            WorldState world,
            ObjectMapper json,
            CustomerSession customer,
            Instant currentTime) {
        return List.of(
                new ListOrdersTool(world, json, customer),
                new OrderLookupTool(world, json, customer),
                new ProductSearchTool(world, json),
                new EarlyRisersPromotionTool(json, customer, currentTime),
                new EscalateToHumanTool(json));
    }
}

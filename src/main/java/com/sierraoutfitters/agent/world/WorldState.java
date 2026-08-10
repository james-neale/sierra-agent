package com.sierraoutfitters.agent.world;

import com.sierraoutfitters.agent.domain.CustomerOrder;
import com.sierraoutfitters.agent.domain.Product;
import com.sierraoutfitters.agent.events.CustomerOrderImported;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.events.ProductImported;
import com.sierraoutfitters.agent.events.WorldEvent;
import com.sierraoutfitters.agent.events.ConversationEvent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record WorldState(
        long version,
        Map<String, CustomerOrder> ordersByNumber,
        Map<String, Product> productsBySku
) {
    public WorldState {
        ordersByNumber = Collections.unmodifiableMap(new LinkedHashMap<>(ordersByNumber));
        productsBySku = Collections.unmodifiableMap(new LinkedHashMap<>(productsBySku));
    }

    public static WorldState empty() {
        return new WorldState(0, Map.of(), Map.of());
    }

    public static WorldState fold(Iterable<EventEnvelope> events) {
        WorldState state = empty();
        for (EventEnvelope event : events) {
            state = state.apply(event);
        }
        return state;
    }

    public WorldState apply(EventEnvelope envelope) {
        if (envelope.sequence() != version + 1) {
            throw new IllegalArgumentException(
                    "Expected event sequence " + (version + 1) + " but received " + envelope.sequence());
        }

        Map<String, CustomerOrder> orders = new LinkedHashMap<>(ordersByNumber);
        Map<String, Product> products = new LinkedHashMap<>(productsBySku);
        WorldEvent event = envelope.event();

        switch (event) {
            case CustomerOrderImported imported ->
                    orders.put(imported.order().orderNumber(), imported.order());
            case ProductImported imported ->
                    products.put(imported.product().sku(), imported.product());
            case ConversationEvent ignored -> {
                // Conversation events belong to the ConversationState projection.
            }
        }

        return new WorldState(envelope.sequence(), orders, products);
    }
}

package com.sierraoutfitters.agent.events;

import com.sierraoutfitters.agent.domain.CustomerOrder;

import java.util.Objects;

public record CustomerOrderImported(CustomerOrder order) implements WorldEvent {
    public CustomerOrderImported {
        Objects.requireNonNull(order, "order");
    }
}

package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record EventToAppend(UUID eventId, WorldEvent event) {
    public EventToAppend {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(event, "event");
    }
}

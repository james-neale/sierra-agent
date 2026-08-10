package com.sierraoutfitters.agent.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record EventEnvelope(
        long sequence,
        UUID eventId,
        Instant recordedAt,
        WorldEvent event
) {
    public EventEnvelope {
        if (sequence < 1) {
            throw new IllegalArgumentException("sequence must be positive");
        }
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(event, "event");
    }
}

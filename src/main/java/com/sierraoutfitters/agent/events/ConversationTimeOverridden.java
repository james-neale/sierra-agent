package com.sierraoutfitters.agent.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ConversationTimeOverridden(UUID conversationId, String currentTime)
        implements ConversationEvent {
    public ConversationTimeOverridden {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(currentTime, "currentTime");
        Instant.parse(currentTime);
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.overrideCurrentTime(Instant.parse(currentTime));
    }
}

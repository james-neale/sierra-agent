package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record ConversationTimeOverrideCleared(UUID conversationId)
        implements ConversationEvent {
    public ConversationTimeOverrideCleared {
        Objects.requireNonNull(conversationId, "conversationId");
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.clearCurrentTimeOverride();
    }
}

package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record ConversationAgentBehaviorSet(
        UUID conversationId, String name, String instructions) implements ConversationEvent {
    public ConversationAgentBehaviorSet {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(instructions, "instructions");
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.setAgentBehavior(name, instructions);
    }
}

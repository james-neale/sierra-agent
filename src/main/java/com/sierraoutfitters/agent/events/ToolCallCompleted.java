package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record ToolCallCompleted(
        UUID conversationId,
        String callId,
        String output
) implements ConversationEvent {
    public ToolCallCompleted {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(callId, "callId");
        Objects.requireNonNull(output, "output");
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.completeToolCall(callId, output);
    }
}

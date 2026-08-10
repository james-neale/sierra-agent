package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record ToolCallRequested(
        UUID conversationId,
        String callId,
        String toolName,
        String arguments
) implements ConversationEvent {
    public ToolCallRequested {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(callId, "callId");
        Objects.requireNonNull(toolName, "toolName");
        Objects.requireNonNull(arguments, "arguments");
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.requestToolCall(callId, toolName, arguments);
    }
}

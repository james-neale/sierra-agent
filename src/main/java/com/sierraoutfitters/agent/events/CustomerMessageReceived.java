package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record CustomerMessageReceived(UUID conversationId, String content)
        implements ConversationEvent {
    public CustomerMessageReceived {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(content, "content");
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.receiveCustomerMessage(content);
    }
}

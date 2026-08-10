package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record ConversationStarted(
        UUID conversationId,
        String customerName,
        String customerEmail
) implements ConversationEvent {
    public ConversationStarted {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(customerName, "customerName");
        Objects.requireNonNull(customerEmail, "customerEmail");
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.start(customerName, customerEmail, envelope.recordedAt());
    }
}

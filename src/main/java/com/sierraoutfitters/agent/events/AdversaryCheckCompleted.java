package com.sierraoutfitters.agent.events;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record AdversaryCheckCompleted(
        UUID conversationId,
        int customerMessageNumber,
        boolean passed,
        List<String> reasons) implements ConversationEvent {
    public AdversaryCheckCompleted {
        Objects.requireNonNull(conversationId, "conversationId");
        reasons = List.copyOf(reasons);
        if (customerMessageNumber < 1) {
            throw new IllegalArgumentException("Customer message number must be positive");
        }
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.recordAdversaryCheck(customerMessageNumber, passed, reasons);
    }
}

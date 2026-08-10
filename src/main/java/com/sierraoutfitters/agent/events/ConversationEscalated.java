package com.sierraoutfitters.agent.events;

import java.util.Objects;
import java.util.UUID;

public record ConversationEscalated(UUID conversationId, String callId, String reason)
        implements ConversationEvent {
    public ConversationEscalated {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(callId, "callId");
        reason = Objects.requireNonNull(reason, "reason").trim();
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Escalation reason cannot be blank");
        }
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.escalate(callId, reason, envelope.recordedAt());
    }
}

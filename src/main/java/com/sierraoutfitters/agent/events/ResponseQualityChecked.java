package com.sierraoutfitters.agent.events;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ResponseQualityChecked(
        UUID conversationId,
        int assistantMessageNumber,
        boolean enabled,
        boolean passed,
        List<String> violations) implements ConversationEvent {
    public ResponseQualityChecked {
        Objects.requireNonNull(conversationId, "conversationId");
        violations = List.copyOf(violations);
        if (assistantMessageNumber < 1) {
            throw new IllegalArgumentException("Assistant message number must be positive");
        }
        if (!enabled && !violations.isEmpty()) {
            throw new IllegalArgumentException("A disabled check cannot report violations");
        }
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.recordResponseQuality(
                assistantMessageNumber, enabled, passed, violations);
    }
}

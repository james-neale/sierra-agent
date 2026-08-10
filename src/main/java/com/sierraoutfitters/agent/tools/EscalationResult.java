package com.sierraoutfitters.agent.tools;

import java.util.Objects;
import java.util.Optional;

public record EscalationResult(boolean escalated, String reason, String message)
        implements ToolResult {

    private static final String HANDOFF_MESSAGE =
            "This conversation has been escalated to a human support specialist.";

    public EscalationResult {
        if (!escalated) {
            throw new IllegalArgumentException("An escalation result must be terminal");
        }
        reason = Objects.requireNonNull(reason, "reason").trim();
        if (reason.isEmpty()) {
            throw new IllegalArgumentException("Escalation reason cannot be blank");
        }
        Objects.requireNonNull(message, "message");
    }

    public static EscalationResult requested(String reason) {
        return new EscalationResult(true, reason, HANDOFF_MESSAGE);
    }

    @Override
    public Optional<EscalationResult> escalation() {
        return Optional.of(this);
    }
}

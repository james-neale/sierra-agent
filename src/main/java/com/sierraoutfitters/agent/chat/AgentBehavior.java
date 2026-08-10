package com.sierraoutfitters.agent.chat;

import java.util.Objects;

public record AgentBehavior(String name, String instructions) {
    public AgentBehavior {
        name = Objects.requireNonNull(name, "name").trim();
        instructions = Objects.requireNonNull(instructions, "instructions").trim();
        if (name.isEmpty() || name.length() > 80) {
            throw new IllegalArgumentException("Behavior name must contain 1 to 80 characters");
        }
        if (instructions.isEmpty() || instructions.length() > 20_000) {
            throw new IllegalArgumentException(
                    "Behavior instructions must contain 1 to 20000 characters");
        }
    }
}

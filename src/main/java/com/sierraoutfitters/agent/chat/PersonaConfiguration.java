package com.sierraoutfitters.agent.chat;

import java.util.Objects;

public record PersonaConfiguration(
        String name,
        String instructions,
        int maxResponseCharacters,
        ClosingQuestionPolicy closingQuestionPolicy,
        boolean responseQualityChecksEnabled) {
    public enum ClosingQuestionPolicy {
        OPTIONAL,
        REQUIRED,
        FORBIDDEN
    }

    public static final PersonaConfiguration DEFAULT = new PersonaConfiguration(
            "Sierra Trail Guide",
            "Be warm, concise, and enthusiastic. Use an occasional outdoors reference or "
                    + "mountain emoji without forcing one into every response.",
            600,
            ClosingQuestionPolicy.OPTIONAL,
            true);

    public PersonaConfiguration(String name, String instructions) {
        this(name, instructions, 600, ClosingQuestionPolicy.OPTIONAL, true);
    }

    public PersonaConfiguration {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(instructions, "instructions");
        Objects.requireNonNull(closingQuestionPolicy, "closingQuestionPolicy");
        name = name.trim();
        instructions = instructions.trim();
        if (name.isEmpty() || name.length() > 80) {
            throw new IllegalArgumentException("Persona name must contain 1 to 80 characters");
        }
        if (instructions.isEmpty() || instructions.length() > 1_000) {
            throw new IllegalArgumentException(
                    "Persona instructions must contain 1 to 1000 characters");
        }
        if (maxResponseCharacters < 120 || maxResponseCharacters > 2_000) {
            throw new IllegalArgumentException(
                    "Maximum response characters must be between 120 and 2000");
        }
    }
}

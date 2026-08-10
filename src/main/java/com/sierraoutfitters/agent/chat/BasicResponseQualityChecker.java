package com.sierraoutfitters.agent.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class BasicResponseQualityChecker implements ResponseQualityChecker {
    private static final Pattern SUSPICIOUS_TRAILING_TOKEN = Pattern.compile(
            ".*[^\\p{L}\\p{N}\\p{Punct}\\s][a-zA-Z]{2,}$",
            Pattern.DOTALL);

    @Override
    public Result check(String response, PersonaConfiguration persona) {
        if (!persona.responseQualityChecksEnabled()) {
            return Result.disabled();
        }

        String trimmed = response.trim();
        List<String> violations = new ArrayList<>();
        if (trimmed.length() > persona.maxResponseCharacters()) {
            violations.add("Response has %d characters; persona maximum is %d."
                    .formatted(trimmed.length(), persona.maxResponseCharacters()));
        }

        boolean closesWithQuestion = trimmed.endsWith("?");
        switch (persona.closingQuestionPolicy()) {
            case REQUIRED -> {
                if (!closesWithQuestion) {
                    violations.add("Persona requires the response to close with a question.");
                }
            }
            case FORBIDDEN -> {
                if (closesWithQuestion) {
                    violations.add("Persona forbids closing the response with a question.");
                }
            }
            case OPTIONAL -> {
                // No closing-question constraint.
            }
        }

        if (SUSPICIOUS_TRAILING_TOKEN.matcher(trimmed).matches()) {
            violations.add("Response may contain a malformed token after an emoji or symbol.");
        }
        return new Result(true, violations.isEmpty(), violations);
    }
}

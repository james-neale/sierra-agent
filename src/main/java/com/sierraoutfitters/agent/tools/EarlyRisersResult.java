package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Objects;

@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record EarlyRisersResult(
        boolean eligible,
        String evaluatedAtUtc,
        String pacificTime,
        String validWindow,
        Integer discountPercent,
        String code,
        String message) implements ToolResult {

    public EarlyRisersResult {
        Objects.requireNonNull(evaluatedAtUtc, "evaluatedAtUtc");
        Objects.requireNonNull(pacificTime, "pacificTime");
        Objects.requireNonNull(validWindow, "validWindow");
        if (eligible) {
            Objects.requireNonNull(discountPercent, "An eligible result requires a discount");
            Objects.requireNonNull(code, "An eligible result requires a code");
        } else {
            Objects.requireNonNull(message, "An ineligible result requires a message");
        }
    }

    public static EarlyRisersResult eligible(
            Instant evaluatedAtUtc, ZonedDateTime pacificTime, String validWindow, String code) {
        return new EarlyRisersResult(
                true,
                evaluatedAtUtc.toString(),
                pacificTime.toString(),
                validWindow,
                10,
                code,
                null);
    }

    public static EarlyRisersResult ineligible(
            Instant evaluatedAtUtc, ZonedDateTime pacificTime, String validWindow) {
        return new EarlyRisersResult(
                false,
                evaluatedAtUtc.toString(),
                pacificTime.toString(),
                validWindow,
                null,
                null,
                "The Early Risers Promotion is not currently available.");
    }
}

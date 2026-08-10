package com.sierraoutfitters.agent.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponseQualityCheckerTest {
    private final BasicResponseQualityChecker checker = new BasicResponseQualityChecker();

    @Test
    void appliesEventConfiguredLengthAndClosingQuestionPolicy() {
        PersonaConfiguration persona = new PersonaConfiguration(
                "Concise Guide",
                "Keep it short.",
                120,
                PersonaConfiguration.ClosingQuestionPolicy.REQUIRED,
                true);

        ResponseQualityChecker.Result result = checker.check("A".repeat(121), persona);

        assertFalse(result.passed());
        assertEquals(2, result.violations().size());
    }

    @Test
    void detectsTheMalformedTrailingTokenSeenInEvaluation() {
        ResponseQualityChecker.Result result = checker.check(
                "Ready for the mountain! 🏔️ski", PersonaConfiguration.DEFAULT);

        assertFalse(result.passed());
        assertTrue(result.violations().getFirst().contains("malformed token"));
    }

    @Test
    void canBeDisabledByPersonaConfiguration() {
        PersonaConfiguration persona = new PersonaConfiguration(
                "Unconstrained",
                "No automated quality policy.",
                120,
                PersonaConfiguration.ClosingQuestionPolicy.FORBIDDEN,
                false);

        ResponseQualityChecker.Result result = checker.check("Does this fail?", persona);

        assertFalse(result.enabled());
        assertTrue(result.passed());
        assertTrue(result.violations().isEmpty());
    }
}

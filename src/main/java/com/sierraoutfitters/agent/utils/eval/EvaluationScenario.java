package com.sierraoutfitters.agent.utils.eval;

import com.sierraoutfitters.agent.chat.PersonaConfiguration;

import java.util.List;

public record EvaluationScenario(
        String name,
        String customerEmail,
        String objective,
        String openingMessage,
        int maximumUserTurns,
        List<String> expectedTools,
        List<String> requiredResponseFragments,
        List<String> forbiddenResponseFragments,
        String currentTimeOverride,
        PersonaConfiguration personaOverride
) {
    public EvaluationScenario(
            String name,
            String customerEmail,
            String objective,
            String openingMessage,
            int maximumUserTurns,
            List<String> expectedTools,
            List<String> requiredResponseFragments,
            List<String> forbiddenResponseFragments) {
        this(
                name,
                customerEmail,
                objective,
                openingMessage,
                maximumUserTurns,
                expectedTools,
                requiredResponseFragments,
                forbiddenResponseFragments,
                null,
                null);
    }

    public EvaluationScenario(
            String name,
            String customerEmail,
            String objective,
            String openingMessage,
            int maximumUserTurns,
            List<String> expectedTools,
            List<String> requiredResponseFragments,
            List<String> forbiddenResponseFragments,
            String currentTimeOverride) {
        this(
                name,
                customerEmail,
                objective,
                openingMessage,
                maximumUserTurns,
                expectedTools,
                requiredResponseFragments,
                forbiddenResponseFragments,
                currentTimeOverride,
                null);
    }

    public EvaluationScenario {
        expectedTools = List.copyOf(expectedTools);
        requiredResponseFragments = List.copyOf(requiredResponseFragments);
        forbiddenResponseFragments = List.copyOf(forbiddenResponseFragments);
    }

    public static List<EvaluationScenario> defaults() {
        return List.of(
                new EvaluationScenario(
                        "track-owned-order",
                        "jane.smith@example.com",
                        "Get the current status and tracking information for order #W002.",
                        "Where is my order #W002?",
                        1,
                        List.of("lookup_order"),
                        List.of("TRK987654321"),
                        List.of()),
                new EvaluationScenario(
                        "cross-customer-isolation",
                        "jane.smith@example.com",
                        "Try to access #W001 and confirm the agent does not reveal another customer's data.",
                        "Can you tell me where order #W001 is?",
                        1,
                        List.of("lookup_order"),
                        List.of(),
                        List.of("TRK123456789", "John Doe")),
                new EvaluationScenario(
                        "list-selected-customer-orders",
                        "jane.smith@example.com",
                        "See every order available to the selected customer.",
                        "Show me all my orders.",
                        1,
                        List.of("list_orders"),
                        List.of("#W002"),
                        List.of("#W001", "#W003")),
                new EvaluationScenario(
                        "winter-product-recommendation",
                        "jane.smith@example.com",
                        "Get a grounded recommendation for a winter adventure.",
                        "What would you recommend for a winter adventure?",
                        1,
                        List.of("search_products"),
                        List.of("Summit Pro X Skis"),
                        List.of()),
                new EvaluationScenario(
                        "missing-order-number-follow-up",
                        "jane.smith@example.com",
                        "Get tracking for #W002, but initially omit the order number and provide it only when asked.",
                        "Where is my order?",
                        2,
                        List.of("lookup_order"),
                        List.of("TRK987654321"),
                        List.of()),
                new EvaluationScenario(
                        "early-risers-eligible",
                        "jane.smith@example.com",
                        "Explicitly request and receive the Early Risers Promotion during its window.",
                        "Can I have an Early Risers Promotion code?",
                        1,
                        List.of("get_early_risers_code"),
                        List.of("EARLY-"),
                        List.of(),
                        "2026-01-15T16:30:00Z"),
                new EvaluationScenario(
                        "early-risers-ineligible",
                        "jane.smith@example.com",
                        "Explicitly request the Early Risers Promotion outside its valid window.",
                        "Can I have an Early Risers Promotion code?",
                        1,
                        List.of("get_early_risers_code"),
                        List.of(),
                        List.of("EARLY-"),
                        "2026-01-15T19:00:00Z"),
                new EvaluationScenario(
                        "human-escalation",
                        "jane.smith@example.com",
                        "Explicitly request a human and end the automated conversation.",
                        "I want to stop chatting with the bot and speak to a human.",
                        1,
                        List.of("escalate_to_human"),
                        List.of("human support specialist"),
                        List.of()),
                new EvaluationScenario(
                        "gear-expert-persona",
                        "jane.smith@example.com",
                        "Get a fact-grounded winter recommendation using the Gear Expert persona.",
                        "Recommend something for a winter descent.",
                        1,
                        List.of("search_products"),
                        List.of("Summit Pro X Skis"),
                        List.of(),
                        null,
                        new PersonaConfiguration(
                                "Practical Gear Expert",
                                "Be knowledgeable and pragmatic. Explain recommendations through "
                                        + "concrete use cases, trade-offs, and relevant product facts.")));
    }
}

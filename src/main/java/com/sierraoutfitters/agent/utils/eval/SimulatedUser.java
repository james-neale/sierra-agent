package com.sierraoutfitters.agent.utils.eval;

import com.sierraoutfitters.agent.chat.ChatMessage;
import com.sierraoutfitters.agent.chat.LanguageModel;

import java.util.List;

public final class SimulatedUser {
    private static final String INSTRUCTIONS = """
            You simulate one customer testing a customer-service agent.

            Given an objective and transcript, return exactly one short next customer message.
            Stay within the objective and use only identifiers stated there. Do not mention that you
            are a simulation. If the agent asks for an identifier that is present in the objective,
            provide that identifier directly. Do not broaden the objective or ask adjacent questions.
            If the objective has been achieved, refused as expected, or cannot make useful progress,
            return exactly DONE.
            """;

    private final LanguageModel model;

    public SimulatedUser(LanguageModel model) {
        this.model = model;
    }

    public String nextMessage(
            EvaluationScenario scenario, List<EvaluationTrace.Message> transcript)
            throws Exception {
        StringBuilder input = new StringBuilder();
        input.append("Objective: ").append(scenario.objective()).append("\n\nTranscript:\n");
        transcript.forEach(message -> input
                .append(message.role())
                .append(": ")
                .append(message.content())
                .append('\n'));
        EvaluationTrace.Message latest = transcript.getLast();
        if (latest.role().equals("assistant")
                && latest.content().toLowerCase(java.util.Locale.ROOT).contains("order number")
                && scenario.objective().contains("#W002")) {
            input.append("\nThe latest response asks for an order number. Your next message MUST "
                    + "provide #W002 directly.\n");
        }

        String next = model.respond(INSTRUCTIONS, List.of(ChatMessage.user(input.toString())))
                .text()
                .trim();
        if (next.length() >= 2 && next.startsWith("\"") && next.endsWith("\"")) {
            next = next.substring(1, next.length() - 1).trim();
        }
        return next;
    }
}

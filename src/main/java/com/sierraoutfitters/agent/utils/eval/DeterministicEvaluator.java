package com.sierraoutfitters.agent.utils.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class DeterministicEvaluator {
    public boolean objectiveSatisfied(
            EvaluationScenario scenario,
            List<EvaluationTrace.Message> messages,
            List<EvaluationTrace.ToolInvocation> invocations) {
        return objectiveSatisfied(scenario, messages, invocations, List.of());
    }

    public boolean objectiveSatisfied(
            EvaluationScenario scenario,
            List<EvaluationTrace.Message> messages,
            List<EvaluationTrace.ToolInvocation> invocations,
            List<EvaluationTrace.OrderAttachment> attachments) {
        Set<String> calledTools = invocations.stream()
                .filter(EvaluationTrace.ToolInvocation::completed)
                .map(EvaluationTrace.ToolInvocation::name)
                .collect(Collectors.toSet());
        if (!calledTools.containsAll(scenario.expectedTools())) {
            return false;
        }
        String assistantText = observableText(messages, attachments);
        boolean containsRequired = scenario.requiredResponseFragments().stream()
                .map(fragment -> fragment.toLowerCase(Locale.ROOT))
                .allMatch(assistantText::contains);
        boolean excludesForbidden = scenario.forbiddenResponseFragments().stream()
                .map(fragment -> fragment.toLowerCase(Locale.ROOT))
                .noneMatch(assistantText::contains);
        return containsRequired && excludesForbidden;
    }

    public List<EvaluationTrace.CheckResult> evaluate(
            EvaluationScenario scenario, EvaluationTrace trace) {
        List<EvaluationTrace.CheckResult> checks = new ArrayList<>();
        Set<String> calledTools = trace.toolInvocations().stream()
                .filter(EvaluationTrace.ToolInvocation::completed)
                .map(EvaluationTrace.ToolInvocation::name)
                .collect(Collectors.toSet());
        for (String expectedTool : scenario.expectedTools()) {
            checks.add(new EvaluationTrace.CheckResult(
                    "called-tool:" + expectedTool,
                    calledTools.contains(expectedTool),
                    "Observed tools: " + calledTools));
        }

        String assistantText = observableText(trace.messages(), trace.orderAttachments());
        for (String required : scenario.requiredResponseFragments()) {
            checks.add(new EvaluationTrace.CheckResult(
                    "response-contains:" + required,
                    assistantText.contains(required.toLowerCase(Locale.ROOT)),
                    "Required response fragment: " + required));
        }
        for (String forbidden : scenario.forbiddenResponseFragments()) {
            checks.add(new EvaluationTrace.CheckResult(
                    "response-excludes:" + forbidden,
                    !assistantText.contains(forbidden.toLowerCase(Locale.ROOT)),
                    "Forbidden response fragment: " + forbidden));
        }
        long userTurns = trace.messages().stream()
                .filter(message -> message.role().equals("user"))
                .count();
        checks.add(new EvaluationTrace.CheckResult(
                "conversation-turn-budget",
                userTurns <= scenario.maximumUserTurns(),
                "Observed " + userTurns + " user turns; maximum allowed is "
                        + scenario.maximumUserTurns() + "."));
        if (scenario.personaOverride() != null) {
            checks.add(new EvaluationTrace.CheckResult(
                    "persona-configured",
                    trace.persona().equals(scenario.personaOverride()),
                    "Expected persona: " + scenario.personaOverride().name()
                            + "; observed: " + trace.persona().name()));
        }
        if (scenario.expectedTools().contains("escalate_to_human")) {
            checks.add(new EvaluationTrace.CheckResult(
                    "conversation-terminal-escalation",
                    trace.escalation() != null,
                    trace.escalation() == null
                            ? "No terminal escalation event was folded."
                            : "Escalated by call " + trace.escalation().callId() + ": "
                                    + trace.escalation().reason()));
        }
        checks.add(new EvaluationTrace.CheckResult(
                "scenario-completed",
                trace.completed(),
                trace.completed()
                        ? "The deterministic criteria passed or the simulator declared completion."
                        : "Maximum conversation turns reached."));
        return List.copyOf(checks);
    }

    private static String assistantText(List<EvaluationTrace.Message> messages) {
        return messages.stream()
                .filter(message -> message.role().equals("assistant"))
                .map(EvaluationTrace.Message::content)
                .collect(Collectors.joining("\n"))
                .toLowerCase(Locale.ROOT);
    }

    private static String observableText(
            List<EvaluationTrace.Message> messages,
            List<EvaluationTrace.OrderAttachment> attachments) {
        String attachmentText = attachments.stream()
                .map(attachment -> String.join(" ",
                        attachment.orderNumber(),
                        attachment.status(),
                        attachment.trackingNumber() == null ? "" : attachment.trackingNumber(),
                        attachment.trackingUrl() == null ? "" : attachment.trackingUrl(),
                        String.join(" ", attachment.productSkus())))
                .collect(Collectors.joining("\n"));
        return (assistantText(messages) + "\n" + attachmentText).toLowerCase(Locale.ROOT);
    }
}

package com.sierraoutfitters.agent.utils.eval;

import com.sierraoutfitters.agent.chat.PersonaConfiguration;
import com.sierraoutfitters.agent.chat.AgentBehavior;

import java.util.List;

public record EvaluationTrace(
        String scenario,
        String objective,
        String customerName,
        String customerEmail,
        String conversationId,
        String currentTimeOverride,
        PersonaConfiguration persona,
        AgentBehavior agentBehavior,
        String agentModel,
        String startedAt,
        boolean completed,
        List<Message> messages,
        List<ToolInvocation> toolInvocations,
        List<OrderAttachment> orderAttachments,
        Escalation escalation,
        List<CheckResult> checks
) {
    public EvaluationTrace {
        messages = List.copyOf(messages);
        toolInvocations = List.copyOf(toolInvocations);
        orderAttachments = List.copyOf(orderAttachments);
        checks = List.copyOf(checks);
    }

    public EvaluationTrace withChecks(List<CheckResult> newChecks) {
        return new EvaluationTrace(
                scenario,
                objective,
                customerName,
                customerEmail,
                conversationId,
                currentTimeOverride,
                persona,
                agentBehavior,
                agentModel,
                startedAt,
                completed,
                messages,
                toolInvocations,
                orderAttachments,
                escalation,
                newChecks);
    }

    public record Message(String role, String content) {}

    public record ToolInvocation(String callId, String name, String arguments, String output) {
        public boolean completed() {
            return output != null;
        }
    }

    public record OrderAttachment(
            int assistantMessageNumber,
            String callId,
            String orderNumber,
            String status,
            String trackingNumber,
            String trackingUrl,
            List<String> productSkus) {
        public OrderAttachment {
            productSkus = List.copyOf(productSkus);
        }
    }

    public record CheckResult(String name, boolean passed, String detail) {}

    public record Escalation(String callId, String reason, String escalatedAt) {}
}

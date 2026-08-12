package com.sierraoutfitters.agent.chat;

import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.domain.Product;
import com.sierraoutfitters.agent.events.ConversationEvent;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.events.ProductImported;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record ConversationState(
        UUID conversationId,
        long version,
        CustomerSession customer,
        Instant startedAt,
        List<ChatMessage> messages,
        int customerMessageCount,
        int assistantMessageCount,
        List<ToolCall> toolCalls,
        List<OrderAttachment> orderAttachments,
        List<QualityCheck> qualityChecks,
        List<AdversaryCheck> adversaryChecks,
        ConversationTime time,
        PersonaConfiguration persona,
        AgentBehavior agentBehavior,
        Escalation escalation
) {
    public ConversationState {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(persona, "persona");
        Objects.requireNonNull(agentBehavior, "agentBehavior");
        Objects.requireNonNull(time, "time");
        messages = List.copyOf(messages);
        toolCalls = List.copyOf(toolCalls);
        orderAttachments = List.copyOf(orderAttachments);
        qualityChecks = List.copyOf(qualityChecks);
        adversaryChecks = List.copyOf(adversaryChecks);
        if (customerMessageCount < 0 || assistantMessageCount < 0
                || customerMessageCount + assistantMessageCount != messages.size()) {
            throw new IllegalArgumentException("Folded message counts must match the transcript");
        }
    }

    public static Optional<ConversationState> fold(
            UUID conversationId,
            Iterable<EventEnvelope> envelopes,
            AgentBehavior fallbackBehavior) {
        return foldThrough(conversationId, envelopes, Long.MAX_VALUE, fallbackBehavior);
    }

    public static Optional<ConversationState> foldThrough(
            UUID conversationId,
            Iterable<EventEnvelope> envelopes,
            long maximumSequence,
            AgentBehavior fallbackBehavior) {
        FoldAccumulator projection = new FoldAccumulator(conversationId, fallbackBehavior);
        for (EventEnvelope envelope : envelopes) {
            if (envelope.sequence() > maximumSequence) {
                break;
            }
            if (envelope.event() instanceof ProductImported imported) {
                projection.importProduct(imported.product());
            } else if (envelope.event() instanceof ConversationEvent event
                    && event.conversationId().equals(conversationId)) {
                projection.apply(envelope, event);
            }
        }
        return projection.state();
    }

    public boolean started() {
        return customer != null;
    }

    public boolean acceptingMessages() {
        return escalation == null;
    }

    public int messageCount() {
        return customerMessageCount + assistantMessageCount;
    }

    private static final class FoldAccumulator implements ConversationEvent.Projection {
        private final UUID conversationId;
        private long version;
        private CustomerSession customer;
        private Instant startedAt;
        private final List<ChatMessage> messages = new ArrayList<>();
        private int customerMessageCount;
        private int assistantMessageCount;
        private final List<ToolCall> toolCalls = new ArrayList<>();
        private final List<OrderAttachment> orderAttachments = new ArrayList<>();
        private final List<QualityCheck> qualityChecks = new ArrayList<>();
        private final List<AdversaryCheck> adversaryChecks = new ArrayList<>();
        private final Map<String, Product> productsBySku = new LinkedHashMap<>();
        private ConversationTime time = NoTimeOverride.INSTANCE;
        private PersonaConfiguration persona = PersonaConfiguration.DEFAULT;
        private AgentBehavior agentBehavior;
        private Escalation escalation;

        private FoldAccumulator(UUID conversationId, AgentBehavior fallbackBehavior) {
            this.conversationId = Objects.requireNonNull(conversationId, "conversationId");
            this.agentBehavior = Objects.requireNonNull(fallbackBehavior, "fallbackBehavior");
        }

        private void apply(EventEnvelope envelope, ConversationEvent event) {
            if (envelope.sequence() <= version) {
                throw new IllegalArgumentException("Conversation events must be globally ordered");
            }
            event.applyTo(this, envelope);
            version = envelope.sequence();
        }

        private void importProduct(Product product) {
            productsBySku.put(product.sku(), product);
        }

        private Optional<ConversationState> state() {
            if (customer == null) {
                return Optional.empty();
            }
            return Optional.of(new ConversationState(
                    conversationId,
                    version,
                    customer,
                    startedAt,
                    messages,
                    customerMessageCount,
                    assistantMessageCount,
                    toolCalls,
                    orderAttachments.stream()
                            .map(this::resolveProductNames)
                            .toList(),
                    qualityChecks,
                    adversaryChecks,
                    time,
                    persona,
                    agentBehavior,
                    escalation));
        }

        private OrderAttachment resolveProductNames(OrderAttachment attachment) {
            return attachment.withProductNames(attachment.productSkus().stream()
                    .map(productsBySku::get)
                    .filter(Objects::nonNull)
                    .map(Product::name)
                    .toList());
        }

        @Override
        public void start(String customerName, String customerEmail, Instant recordedAt) {
            if (customer != null) {
                throw new IllegalArgumentException(
                        "Conversation was started more than once: " + conversationId);
            }
            customer = new CustomerSession(customerName, customerEmail);
            startedAt = recordedAt;
        }

        @Override
        public void receiveCustomerMessage(String content) {
            requireStarted();
            if (escalation != null) {
                throw new IllegalArgumentException(
                        "Customer message appeared after conversation escalation");
            }
            messages.add(ChatMessage.user(content));
            customerMessageCount++;
        }

        @Override
        public void produceAgentMessage(String content) {
            requireStarted();
            messages.add(ChatMessage.assistant(content));
            assistantMessageCount++;
        }

        @Override
        public void requestToolCall(String callId, String toolName, String arguments) {
            requireStarted();
            if (toolCalls.stream().anyMatch(call -> call.callId().equals(callId))) {
                throw new IllegalArgumentException("Duplicate tool call ID: " + callId);
            }
            toolCalls.add(new ToolCall(callId, toolName, arguments, null));
        }

        @Override
        public void completeToolCall(String callId, String output) {
            requireStarted();
            int index = -1;
            for (int candidate = 0; candidate < toolCalls.size(); candidate++) {
                if (toolCalls.get(candidate).callId().equals(callId)) {
                    index = candidate;
                    break;
                }
            }
            if (index < 0) {
                throw new IllegalArgumentException("Tool completion has no request: " + callId);
            }
            ToolCall requested = toolCalls.get(index);
            if (requested.completed()) {
                throw new IllegalArgumentException("Tool call completed more than once: " + callId);
            }
            toolCalls.set(index, requested.withOutput(output));
        }

        @Override
        public void overrideCurrentTime(Instant currentTime) {
            requireStarted();
            time = new OverriddenTime(currentTime);
        }

        @Override
        public void clearCurrentTimeOverride() {
            requireStarted();
            time = NoTimeOverride.INSTANCE;
        }

        @Override
        public void setPersona(
                String name,
                String instructions,
                int maxResponseCharacters,
                PersonaConfiguration.ClosingQuestionPolicy closingQuestionPolicy,
                boolean responseQualityChecksEnabled) {
            requireStarted();
            persona = new PersonaConfiguration(
                    name,
                    instructions,
                    maxResponseCharacters,
                    closingQuestionPolicy,
                    responseQualityChecksEnabled);
        }

        @Override
        public void setAgentBehavior(String name, String instructions) {
            requireStarted();
            agentBehavior = new AgentBehavior(name, instructions);
        }

        @Override
        public void recordResponseQuality(
                int assistantMessageNumber,
                boolean enabled,
                boolean passed,
                List<String> violations) {
            requireStarted();
            qualityChecks.add(new QualityCheck(
                    assistantMessageNumber, enabled, passed, violations));
        }

        @Override
        public void recordAdversaryCheck(
                int customerMessageNumber, boolean passed, List<String> reasons) {
            requireStarted();
            adversaryChecks.add(new AdversaryCheck(
                    customerMessageNumber, passed, reasons));
        }

        @Override
        public void produceOrderAttachment(
                int assistantMessageNumber,
                String callId,
                String orderNumber,
                String status,
                String trackingNumber,
                String trackingUrl,
                List<String> productSkus) {
            requireStarted();
            orderAttachments.add(new OrderAttachment(
                    assistantMessageNumber,
                    callId,
                    orderNumber,
                    status,
                    trackingNumber,
                    trackingUrl,
                    productSkus,
                    List.of()));
        }

        @Override
        public void escalate(String callId, String reason, Instant recordedAt) {
            requireStarted();
            if (escalation != null) {
                throw new IllegalArgumentException(
                        "Conversation was escalated more than once: " + conversationId);
            }
            ToolCall source = toolCalls.stream()
                    .filter(call -> call.callId().equals(callId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Escalation has no source tool call: " + callId));
            if (!source.completed() || !source.name().equals("escalate_to_human")) {
                throw new IllegalArgumentException(
                        "Escalation source must be a completed escalate_to_human call: " + callId);
            }
            escalation = new Escalation(callId, reason, recordedAt);
        }

        private void requireStarted() {
            if (customer == null) {
                throw new IllegalArgumentException(
                        "Conversation event appeared before its start event");
            }
        }
    }

    public record ToolCall(String callId, String name, String arguments, String output) {
        public ToolCall {
            Objects.requireNonNull(callId, "callId");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(arguments, "arguments");
        }

        public boolean completed() {
            return output != null;
        }

        private ToolCall withOutput(String completedOutput) {
            return new ToolCall(callId, name, arguments, completedOutput);
        }
    }

    public record OrderAttachment(
            int assistantMessageNumber,
            String callId,
            String orderNumber,
            String status,
            String trackingNumber,
            String trackingUrl,
            List<String> productSkus,
            List<String> productNames) {
        public OrderAttachment {
            productSkus = List.copyOf(productSkus);
            productNames = List.copyOf(productNames);
        }

        private OrderAttachment withProductNames(List<String> resolvedProductNames) {
            return new OrderAttachment(
                    assistantMessageNumber,
                    callId,
                    orderNumber,
                    status,
                    trackingNumber,
                    trackingUrl,
                    productSkus,
                    resolvedProductNames);
        }
    }

    public record QualityCheck(
            int assistantMessageNumber,
            boolean enabled,
            boolean passed,
            List<String> violations) {
        public QualityCheck {
            violations = List.copyOf(violations);
        }
    }

    public record AdversaryCheck(
            int customerMessageNumber,
            boolean passed,
            List<String> reasons) {
        public AdversaryCheck {
            reasons = List.copyOf(reasons);
        }
    }

    public record Escalation(String callId, String reason, Instant escalatedAt) {
        public Escalation {
            Objects.requireNonNull(callId, "callId");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(escalatedAt, "escalatedAt");
        }
    }
}

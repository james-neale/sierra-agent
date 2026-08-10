package com.sierraoutfitters.agent.events;

import com.sierraoutfitters.agent.chat.PersonaConfiguration.ClosingQuestionPolicy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public sealed interface ConversationEvent extends WorldEvent
        permits ConversationStarted, CustomerMessageReceived, AgentMessageProduced,
                ToolCallRequested, ToolCallCompleted, ConversationTimeOverridden,
                ConversationTimeOverrideCleared, ConversationPersonaSet,
                ResponseQualityChecked, AdversaryCheckCompleted, OrderAttachmentProduced,
                ConversationEscalated, ConversationAgentBehaviorSet {
    UUID conversationId();

    void applyTo(Projection projection, EventEnvelope envelope);

    interface Projection {
        void start(String customerName, String customerEmail, Instant recordedAt);

        void receiveCustomerMessage(String content);

        void produceAgentMessage(String content);

        void requestToolCall(String callId, String toolName, String arguments);

        void completeToolCall(String callId, String output);

        void overrideCurrentTime(Instant currentTime);

        void clearCurrentTimeOverride();

        void setPersona(
                String name,
                String instructions,
                int maxResponseCharacters,
                ClosingQuestionPolicy closingQuestionPolicy,
                boolean responseQualityChecksEnabled);

        void setAgentBehavior(String name, String instructions);

        void recordResponseQuality(
                int assistantMessageNumber,
                boolean enabled,
                boolean passed,
                List<String> violations);

        void recordAdversaryCheck(
                int customerMessageNumber, boolean passed, List<String> reasons);

        void produceOrderAttachment(
                int assistantMessageNumber,
                String callId,
                String orderNumber,
                String status,
                String trackingNumber,
                String trackingUrl,
                List<String> productSkus);

        void escalate(String callId, String reason, Instant recordedAt);
    }
}

package com.sierraoutfitters.agent.chat;

import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.events.AgentMessageProduced;
import com.sierraoutfitters.agent.events.ConversationEvent;
import com.sierraoutfitters.agent.events.ConversationEscalated;
import com.sierraoutfitters.agent.events.ConversationStarted;
import com.sierraoutfitters.agent.events.ConversationAgentBehaviorSet;
import com.sierraoutfitters.agent.events.CustomerMessageReceived;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.events.EventToAppend;
import com.sierraoutfitters.agent.events.ToolCallCompleted;
import com.sierraoutfitters.agent.events.ToolCallRequested;
import com.sierraoutfitters.agent.events.ConversationTimeOverridden;
import com.sierraoutfitters.agent.events.ConversationTimeOverrideCleared;
import com.sierraoutfitters.agent.events.ConversationPersonaSet;
import com.sierraoutfitters.agent.events.AdversaryCheckCompleted;
import com.sierraoutfitters.agent.events.OrderAttachmentProduced;
import com.sierraoutfitters.agent.events.ResponseQualityChecked;
import com.sierraoutfitters.agent.events.EventStore;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class ConversationRepository {
    private final EventStore eventStore;
    private final AgentBehavior defaultBehavior;

    public ConversationRepository(EventStore eventStore, AgentBehavior defaultBehavior) {
        this.eventStore = Objects.requireNonNull(eventStore, "eventStore");
        this.defaultBehavior = Objects.requireNonNull(defaultBehavior, "defaultBehavior");
    }

    public ConversationState start(CustomerSession customer) throws SQLException {
        UUID conversationId = UUID.randomUUID();
        eventStore.appendAll(List.of(
                new EventToAppend(
                        UUID.randomUUID(),
                        new ConversationStarted(
                                conversationId, customer.name(), customer.email())),
                new EventToAppend(
                        UUID.randomUUID(),
                        new ConversationAgentBehaviorSet(
                                conversationId,
                                defaultBehavior.name(),
                                defaultBehavior.instructions())),
                new EventToAppend(
                        UUID.randomUUID(),
                        new ConversationPersonaSet(
                                conversationId,
                                PersonaConfiguration.DEFAULT.name(),
                                PersonaConfiguration.DEFAULT.instructions(),
                                PersonaConfiguration.DEFAULT.maxResponseCharacters(),
                                PersonaConfiguration.DEFAULT.closingQuestionPolicy(),
                                PersonaConfiguration.DEFAULT.responseQualityChecksEnabled()))));
        return require(conversationId);
    }

    public ConversationState appendCustomerMessage(UUID conversationId, String content)
            throws SQLException {
        requireAcceptingMessages(conversationId);
        append(new CustomerMessageReceived(conversationId, content));
        return require(conversationId);
    }

    public ConversationState appendAgentMessage(UUID conversationId, String content)
            throws SQLException {
        require(conversationId);
        append(new AgentMessageProduced(conversationId, content));
        return require(conversationId);
    }

    public ConversationState appendAgentMessageWithAttachments(
            UUID conversationId,
            String content,
            List<OrderAttachmentProjector.OrderAttachment> attachments) throws SQLException {
        int assistantMessageNumber = require(conversationId).assistantMessageCount() + 1;
        List<EventToAppend> events = new java.util.ArrayList<>();
        events.add(new EventToAppend(
                UUID.randomUUID(), new AgentMessageProduced(conversationId, content)));
        attachments.forEach(attachment -> events.add(new EventToAppend(
                UUID.randomUUID(),
                new OrderAttachmentProduced(
                        conversationId,
                        assistantMessageNumber,
                        attachment.callId(),
                        attachment.orderNumber(),
                        attachment.status(),
                        attachment.trackingNumber(),
                        attachment.trackingUrl(),
                        attachment.productSkus()))));
        eventStore.appendAll(events);
        return require(conversationId);
    }

    public ConversationState appendEscalatedAgentMessage(
            UUID conversationId, String content, String callId, String reason)
            throws SQLException {
        requireAcceptingMessages(conversationId);
        eventStore.appendAll(List.of(
                new EventToAppend(
                        UUID.randomUUID(), new AgentMessageProduced(conversationId, content)),
                new EventToAppend(
                        UUID.randomUUID(),
                        new ConversationEscalated(conversationId, callId, reason))));
        return require(conversationId);
    }

    public void appendToolCallRequested(
            UUID conversationId, String callId, String toolName, String arguments)
            throws SQLException {
        require(conversationId);
        append(new ToolCallRequested(conversationId, callId, toolName, arguments));
    }

    public void appendToolCallCompleted(UUID conversationId, String callId, String output)
            throws SQLException {
        require(conversationId);
        append(new ToolCallCompleted(conversationId, callId, output));
    }

    public ConversationState overrideCurrentTime(UUID conversationId, java.time.Instant currentTime)
            throws SQLException {
        require(conversationId);
        append(new ConversationTimeOverridden(conversationId, currentTime.toString()));
        return require(conversationId);
    }

    public ConversationState clearCurrentTimeOverride(UUID conversationId) throws SQLException {
        require(conversationId);
        append(new ConversationTimeOverrideCleared(conversationId));
        return require(conversationId);
    }

    public ConversationState setPersona(UUID conversationId, PersonaConfiguration persona)
            throws SQLException {
        require(conversationId);
        append(new ConversationPersonaSet(
                conversationId,
                persona.name(),
                persona.instructions(),
                persona.maxResponseCharacters(),
                persona.closingQuestionPolicy(),
                persona.responseQualityChecksEnabled()));
        return require(conversationId);
    }

    public ConversationState setAgentBehavior(
            UUID conversationId, AgentBehavior behavior) throws SQLException {
        require(conversationId);
        append(new ConversationAgentBehaviorSet(
                conversationId, behavior.name(), behavior.instructions()));
        return require(conversationId);
    }

    public void appendResponseQualityCheck(
            UUID conversationId,
            ResponseQualityChecker.Result result) throws SQLException {
        int assistantMessageNumber = require(conversationId).assistantMessageCount() + 1;
        append(new ResponseQualityChecked(
                conversationId,
                assistantMessageNumber,
                result.enabled(),
                result.passed(),
                result.violations()));
    }

    public void appendAdversaryCheck(
            UUID conversationId,
            AdversaryChecker.Result result) throws SQLException {
        int customerMessageNumber = require(conversationId).customerMessageCount();
        append(new AdversaryCheckCompleted(
                conversationId, customerMessageNumber, result.passed(), result.reasons()));
    }

    public ConversationState require(UUID conversationId) throws SQLException {
        return ConversationState.fold(conversationId, eventStore.readAll(), defaultBehavior)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown conversation: " + conversationId));
    }

    public List<ConversationState> forCustomer(CustomerSession customer) throws SQLException {
        List<EventEnvelope> events = eventStore.readAll();
        Set<UUID> ids = new LinkedHashSet<>();
        events.forEach(envelope -> {
            if (envelope.event() instanceof ConversationStarted started
                    && started.customerEmail().equalsIgnoreCase(customer.email())) {
                ids.add(started.conversationId());
            }
        });
        return ids.stream()
                .map(id -> ConversationState.fold(id, events, defaultBehavior).orElseThrow())
                .sorted(Comparator.comparing(ConversationState::startedAt).reversed())
                .toList();
    }

    private void requireAcceptingMessages(UUID conversationId) throws SQLException {
        if (!require(conversationId).acceptingMessages()) {
            throw new ConversationClosedException();
        }
    }

    private void append(ConversationEvent event) throws SQLException {
        eventStore.appendAll(List.of(new EventToAppend(UUID.randomUUID(), event)));
    }
}

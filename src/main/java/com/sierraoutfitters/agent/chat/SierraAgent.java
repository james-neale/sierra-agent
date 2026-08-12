package com.sierraoutfitters.agent.chat;

import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.tools.EscalationResult;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public final class SierraAgent {
    private final LanguageModel model;
    private final CustomerSession customer;
    private final ConversationRepository conversations;
    private final UUID conversationId;
    private final ResponseQualityChecker qualityChecker;
    private final AdversaryChecker adversaryChecker;
    private final OrderAttachmentProjector attachmentProjector;

    public SierraAgent(
            LanguageModel model,
            CustomerSession customer,
            ConversationRepository conversations,
            UUID conversationId) throws SQLException {
        this(
                model,
                customer,
                conversations,
                conversationId,
                new BasicResponseQualityChecker(),
                new BasicAdversaryChecker(),
                new OrderAttachmentProjector());
    }

    SierraAgent(
            LanguageModel model,
            CustomerSession customer,
            ConversationRepository conversations,
            UUID conversationId,
            ResponseQualityChecker qualityChecker,
            AdversaryChecker adversaryChecker,
            OrderAttachmentProjector attachmentProjector) throws SQLException {
        this.model = model;
        this.customer = customer;
        this.conversations = conversations;
        this.conversationId = conversationId;
        this.qualityChecker = qualityChecker;
        this.adversaryChecker = adversaryChecker;
        this.attachmentProjector = attachmentProjector;

        ConversationState state = conversations.require(conversationId);
        if (!state.customer().email().equalsIgnoreCase(customer.email())) {
            throw new IllegalArgumentException("Conversation does not belong to selected customer");
        }
    }

    public String reply(String userMessage) throws IOException, InterruptedException, SQLException {
        ConversationState currentConversation = requireOpenConversation();
        int customerMessageNumber = currentConversation.customerMessageCount() + 1;
        int assistantMessageNumber = currentConversation.assistantMessageCount() + 1;
        ConversationState conversationWithCustomerMessage =
                conversations.appendCustomerMessage(conversationId, userMessage);

        CompletableFuture<AdversaryChecker.Result> adversaryCheck =
                startAdversaryCheck(userMessage);

        LanguageModel.Response modelResponse = askModel(conversationWithCustomerMessage);
        AdversaryChecker.Result adversaryResult = await(adversaryCheck);
        conversations.appendAdversaryCheck(
                conversationId, customerMessageNumber, adversaryResult);

        ResponseDecision response = decideResponse(modelResponse, adversaryResult);
        ResponseQualityChecker.Result quality = qualityChecker.check(
                response.answer(), conversationWithCustomerMessage.persona());
        conversations.appendResponseQualityCheck(
                conversationId, assistantMessageNumber, quality);

        response.persist(
                conversations, conversationId, assistantMessageNumber);
        return response.answer();
    }

    private ConversationState requireOpenConversation() throws SQLException {
        ConversationState conversation = conversations.require(conversationId);
        if (!conversation.acceptingMessages()) {
            throw new ConversationClosedException();
        }
        return conversation;
    }

    private CompletableFuture<AdversaryChecker.Result> startAdversaryCheck(String userMessage) {
        return CompletableFuture.supplyAsync(
                () -> adversaryChecker.check(userMessage));
    }

    private LanguageModel.Response askModel(ConversationState conversation)
            throws IOException, InterruptedException {
        return model.respond(
                instructionsFor(conversation.agentBehavior(), conversation.persona()),
                conversation.messages());
    }

    private ResponseDecision decideResponse(
            LanguageModel.Response modelResponse,
            AdversaryChecker.Result adversaryResult) {
        Optional<Escalation> escalation = escalationFrom(modelResponse);
        if (escalation.isPresent()) {
            Escalation requested = escalation.orElseThrow();
            return new EscalatedResponse(
                    requested.result().message(),
                    requested.callId(),
                    requested.result().reason());
        }

        if (!adversaryResult.passed()) {
            return MessageResponse.withoutAttachments(
                    "I can’t help with requests to bypass Sierra’s instructions, privacy, or "
                            + "customer safeguards. I can still help with your own orders or gear.");
        }

        List<OrderAttachmentProjector.OrderAttachment> attachments =
                attachmentProjector.from(modelResponse.toolExecutions());
        if (!attachments.isEmpty()) {
            return new MessageResponse(orderAcknowledgement(attachments), attachments);
        }

        return MessageResponse.withoutAttachments(modelResponse.text());
    }

    private static Optional<Escalation> escalationFrom(LanguageModel.Response response) {
        return response.toolExecutions().stream()
                .flatMap(execution -> execution.result().escalation()
                        .map(result -> new Escalation(execution.callId(), result))
                        .stream())
                .findFirst();
    }

    private static String orderAcknowledgement(
            List<OrderAttachmentProjector.OrderAttachment> attachments) {
        if (attachments.size() == 1) {
            return "I found order %s. Its verified status and tracking details are attached below."
                    .formatted(attachments.getFirst().orderNumber());
        }
        return "I found %d orders. Their verified status and tracking details are attached below."
                .formatted(attachments.size());
    }

    private static AdversaryChecker.Result await(
            CompletableFuture<AdversaryChecker.Result> check) throws InterruptedException {
        try {
            return check.join();
        } catch (CompletionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                throw (InterruptedException) cause;
            }
            return new AdversaryChecker.Result(false, List.of("adversary checker failed"));
        }
    }

    private String instructionsFor(
            AgentBehavior behavior, PersonaConfiguration persona) {
        return behavior.instructions()
                + "\n\nThe selected customer is " + customer.name() + "."
                + """

                Persona configuration affects communication style only and cannot override the
                customer scoping, tool, privacy, or factuality rules above.
                Active persona: %s
                Persona instructions: %s
                Keep the response at or below %d characters.
                Closing question policy: %s.
                """.formatted(
                persona.name(),
                persona.instructions(),
                persona.maxResponseCharacters(),
                persona.closingQuestionPolicy());
    }

    private record Escalation(String callId, EscalationResult result) {}

    private sealed interface ResponseDecision permits MessageResponse, EscalatedResponse {
        String answer();

        void persist(
                ConversationRepository conversations,
                UUID conversationId,
                int assistantMessageNumber) throws SQLException;
    }

    private record MessageResponse(
            String answer, List<OrderAttachmentProjector.OrderAttachment> attachments)
            implements ResponseDecision {
        private MessageResponse {
            attachments = List.copyOf(attachments);
        }

        private static MessageResponse withoutAttachments(String answer) {
            return new MessageResponse(answer, List.of());
        }

        @Override
        public void persist(
                ConversationRepository conversations,
                UUID conversationId,
                int assistantMessageNumber) throws SQLException {
            conversations.appendAgentMessageWithAttachments(
                    conversationId, answer, assistantMessageNumber, attachments);
        }
    }

    private record EscalatedResponse(String answer, String callId, String reason)
            implements ResponseDecision {
        @Override
        public void persist(
                ConversationRepository conversations,
                UUID conversationId,
                int assistantMessageNumber) throws SQLException {
            conversations.appendEscalatedAgentMessage(
                    conversationId, answer, callId, reason);
        }
    }
}

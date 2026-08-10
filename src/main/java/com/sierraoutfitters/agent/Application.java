package com.sierraoutfitters.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.chat.OpenAiResponsesClient;
import com.sierraoutfitters.agent.chat.SierraAgent;
import com.sierraoutfitters.agent.chat.ConversationRepository;
import com.sierraoutfitters.agent.chat.ConversationState;
import com.sierraoutfitters.agent.chat.PersistedToolCallRecorder;
import com.sierraoutfitters.agent.utils.config.ApiKeyLoader;
import com.sierraoutfitters.agent.utils.config.AgentBehaviorLoader;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.utils.console.CustomerSelector;
import com.sierraoutfitters.agent.utils.console.ConversationSelector;
import com.sierraoutfitters.agent.utils.db.DatabaseConfig;
import com.sierraoutfitters.agent.utils.db.JdbcEventStore;
import com.sierraoutfitters.agent.tools.CustomerServiceToolSet;
import com.sierraoutfitters.agent.world.WorldState;

import java.util.List;
import java.util.Scanner;

public final class Application {
    private Application() {}

    public static void main(String[] args) throws Exception {
        ObjectMapper json = new ObjectMapper();
        String apiKey = ApiKeyLoader.load(json);
        String model = System.getenv().getOrDefault("OPENAI_MODEL", "gpt-4.1-mini");

        JdbcEventStore eventStore = new JdbcEventStore(DatabaseConfig.fromEnvironment(), json);
        eventStore.initialize();
        List<EventEnvelope> events = eventStore.readAll();
        if (events.isEmpty()) {
            throw new IllegalStateException(
                    "The event store is empty. Run SeedEventsApplication before starting chat.");
        }
        WorldState world = WorldState.fold(events);

        try (Scanner input = new Scanner(System.in)) {
            CustomerSession customer = new CustomerSelector().select(world, input, System.out);
            ConversationRepository conversations = new ConversationRepository(
                    eventStore, AgentBehaviorLoader.load());
            ConversationState conversation = new ConversationSelector().select(
                    conversations, customer, input, System.out);
            OpenAiResponsesClient languageModel = new OpenAiResponsesClient(
                    json,
                    apiKey,
                    model,
                    CustomerServiceToolSet.create(
                            world,
                            json,
                            customer,
                            conversation.currentTimeOverride() == null
                                    ? java.time.Instant.now()
                                    : conversation.currentTimeOverride()),
                    new PersistedToolCallRecorder(
                            conversations, conversation.conversationId()));
            SierraAgent agent = new SierraAgent(
                    languageModel, customer, conversations, conversation.conversationId());

            System.out.printf(
                    "Selected customer: %s. Conversation: %s. Agent ready (%d events folded).%n",
                    customer.name(), conversation.conversationId(), world.version());
            if (!conversation.messages().isEmpty()) {
                System.out.println("Replayed conversation:");
                conversation.messages().forEach(message -> System.out.printf(
                        "%s: %s%n",
                        message.role().equals("user") ? "You" : "Sierra",
                        message.content()));
            }
            System.out.println("Type 'exit' to leave.");
            while (true) {
                System.out.print("You: ");
                if (!input.hasNextLine()) {
                    break;
                }
                String message = input.nextLine().trim();
                if (message.equalsIgnoreCase("exit") || message.equalsIgnoreCase("quit")) {
                    break;
                }
                if (message.isEmpty()) {
                    continue;
                }
                System.out.println("Sierra: " + agent.reply(message));
                ConversationState replayed = conversations.require(conversation.conversationId());
                int assistantMessageNumber = (int) replayed.messages().stream()
                        .filter(chatMessage -> chatMessage.role().equals("assistant"))
                        .count();
                replayed.orderAttachments().stream()
                        .filter(attachment -> attachment.assistantMessageNumber()
                                == assistantMessageNumber)
                        .forEach(attachment -> {
                            System.out.printf(
                                    "Order attachment: %s · %s · items %s%n",
                                    attachment.orderNumber(),
                                    attachment.status(),
                                    String.join(", ", attachment.productSkus()));
                            if (attachment.trackingUrl() != null) {
                                System.out.println("Track with USPS: " + attachment.trackingUrl());
                            }
                        });
                if (!replayed.acceptingMessages()) {
                    System.out.println("Conversation escalated. No further messages are accepted.");
                    break;
                }
            }
        }
    }

}

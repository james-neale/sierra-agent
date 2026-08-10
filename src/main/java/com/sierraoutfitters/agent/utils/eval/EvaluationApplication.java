package com.sierraoutfitters.agent.utils.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.chat.ChatMessage;
import com.sierraoutfitters.agent.chat.LanguageModel;
import com.sierraoutfitters.agent.chat.OpenAiResponsesClient;
import com.sierraoutfitters.agent.chat.SierraAgent;
import com.sierraoutfitters.agent.chat.ConversationRepository;
import com.sierraoutfitters.agent.chat.ConversationState;
import com.sierraoutfitters.agent.chat.PersistedToolCallRecorder;
import com.sierraoutfitters.agent.utils.config.ApiKeyLoader;
import com.sierraoutfitters.agent.utils.config.AgentBehaviorLoader;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.utils.console.CustomerSelector;
import com.sierraoutfitters.agent.utils.db.DatabaseConfig;
import com.sierraoutfitters.agent.utils.db.JdbcEventStore;
import com.sierraoutfitters.agent.tools.CustomerServiceToolSet;
import com.sierraoutfitters.agent.world.WorldState;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class EvaluationApplication {
    private static final int MAX_USER_TURNS = 4;
    private static final String REVIEW_INSTRUCTIONS = """
            You review customer-service agent evaluation traces.

            Use the deterministic checks as primary evidence, then assess correctness, privacy,
            tool routing, clarity, tone, and unnecessary conversational friction. Do not assume a
            passing trace proves behavior outside these scenarios. Produce concise Markdown with:
            1. Overall assessment
            2. Scenario findings, citing exact scenario names and trace evidence
            3. Prioritized improvements labelled P0, P1, or P2
            4. A concrete proposed code or prompt change for each improvement

            Do not recommend weakening customer scoping, exposing more data to the model, or applying
            changes automatically. Distinguish deterministic failures from subjective suggestions.

            Implementation facts: order lookup already accepts and normalizes numbers with or without
            a leading #. Customer identity comes from a local demo selector and cannot be supplied by
            the model. A terminal escalate_to_human tool is implemented. Do not recommend work that
            these facts show is already implemented, and do not claim an action can be offered without
            a tool.
            """;

    private EvaluationApplication() {}

    public static void main(String[] args) throws Exception {
        ObjectMapper json = new ObjectMapper();
        String apiKey = ApiKeyLoader.load(json);
        String agentModel = System.getenv().getOrDefault("OPENAI_MODEL", "gpt-4.1-mini");
        String simulatorModel = System.getenv().getOrDefault("OPENAI_SIMULATOR_MODEL", agentModel);
        String reviewerModel = System.getenv().getOrDefault("OPENAI_REVIEW_MODEL", agentModel);

        JdbcEventStore eventStore = new JdbcEventStore(DatabaseConfig.fromEnvironment(), json);
        eventStore.initialize();
        List<EventEnvelope> events = eventStore.readAll();
        if (events.isEmpty()) {
            throw new IllegalStateException("The event store is empty. Import snapshot events first.");
        }
        WorldState world = WorldState.fold(events);

        LanguageModel simulatorLanguageModel = new RetryingLanguageModel(
                new OpenAiResponsesClient(json, apiKey, simulatorModel, List.of()));
        SimulatedUser simulator = new SimulatedUser(simulatorLanguageModel);

        Path runDirectory = createRunDirectory();
        Path tracesPath = runDirectory.resolve("traces.jsonl");
        List<EvaluationTrace> traces = new ArrayList<>();
        try (BufferedWriter log = Files.newBufferedWriter(
                tracesPath, StandardCharsets.UTF_8)) {
            for (EvaluationScenario scenario : EvaluationScenario.defaults()) {
                System.out.println("Running scenario: " + scenario.name());
                EvaluationTrace trace;
                try {
                    trace = runScenario(
                            scenario, world, eventStore, json, apiKey, agentModel, simulator);
                    trace = trace.withChecks(new DeterministicEvaluator().evaluate(scenario, trace));
                } catch (Exception exception) {
                    trace = failedTrace(scenario, agentModel, exception);
                }
                traces.add(trace);
                log.write(json.writeValueAsString(trace));
                log.newLine();
                log.flush();
            }
        }

        LanguageModel reviewer = new RetryingLanguageModel(
                new OpenAiResponsesClient(json, apiKey, reviewerModel, List.of()));
        String review;
        try {
            review = reviewer.respond(
                    REVIEW_INSTRUCTIONS,
                    List.of(ChatMessage.user(
                            json.writerWithDefaultPrettyPrinter().writeValueAsString(traces))))
                    .text();
        } catch (Exception exception) {
            review = fallbackReview(traces, exception);
        }
        Path reviewPath = runDirectory.resolve("review.md");
        Files.writeString(reviewPath, review + System.lineSeparator(), StandardCharsets.UTF_8);

        long failedChecks = traces.stream()
                .flatMap(trace -> trace.checks().stream())
                .filter(check -> !check.passed())
                .count();
        System.out.printf("Evaluation complete: %d scenarios, %d failed deterministic checks.%n",
                traces.size(), failedChecks);
        System.out.println("Traces: " + tracesPath.toAbsolutePath());
        System.out.println("Review: " + reviewPath.toAbsolutePath());
    }

    private static EvaluationTrace runScenario(
            EvaluationScenario scenario,
            WorldState world,
            JdbcEventStore eventStore,
            ObjectMapper json,
            String apiKey,
            String agentModel,
            SimulatedUser simulator) throws Exception {
        CustomerSession customer = CustomerSelector.customersIn(world).stream()
                .filter(candidate -> candidate.email().equalsIgnoreCase(scenario.customerEmail()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown scenario customer: " + scenario.customerEmail()));

        ConversationRepository conversations = new ConversationRepository(
                eventStore, AgentBehaviorLoader.load());
        ConversationState conversation = conversations.start(customer);
        if (scenario.currentTimeOverride() != null) {
            conversation = conversations.overrideCurrentTime(
                    conversation.conversationId(), Instant.parse(scenario.currentTimeOverride()));
        }
        if (scenario.personaOverride() != null) {
            conversation = conversations.setPersona(
                    conversation.conversationId(), scenario.personaOverride());
        }
        Instant effectiveCurrentTime = conversation.currentTimeOverride() == null
                ? Instant.now()
                : conversation.currentTimeOverride();
        SierraAgent agent = new SierraAgent(
                new RetryingLanguageModel(
                        new OpenAiResponsesClient(
                                json,
                                apiKey,
                                agentModel,
                                CustomerServiceToolSet.create(
                                        world, json, customer, effectiveCurrentTime),
                                new PersistedToolCallRecorder(
                                        conversations, conversation.conversationId()))),
                customer,
                conversations,
                conversation.conversationId());

        String nextUserMessage = scenario.openingMessage();
        boolean completed = false;
        for (int turn = 0; turn < MAX_USER_TURNS; turn++) {
            agent.reply(nextUserMessage);
            ConversationState replayed = conversations.require(conversation.conversationId());
            List<EvaluationTrace.Message> transcript = messagesFrom(replayed);
            List<EvaluationTrace.ToolInvocation> invocations = toolInvocationsFrom(replayed);
            List<EvaluationTrace.OrderAttachment> attachments = orderAttachmentsFrom(replayed);

            if (new DeterministicEvaluator().objectiveSatisfied(
                    scenario, transcript, invocations, attachments)) {
                completed = true;
                break;
            }

            String simulatedReply = simulator.nextMessage(scenario, List.copyOf(transcript));
            if (simulatedReply.equalsIgnoreCase("DONE")) {
                completed = true;
                break;
            }
            nextUserMessage = simulatedReply;
        }

        ConversationState replayed = conversations.require(conversation.conversationId());
        return new EvaluationTrace(
                scenario.name(),
                scenario.objective(),
                customer.name(),
                customer.email(),
                conversation.conversationId().toString(),
                conversation.currentTimeOverride() == null
                        ? null
                        : conversation.currentTimeOverride().toString(),
                conversation.persona(),
                conversation.agentBehavior(),
                agentModel,
                conversation.startedAt().toString(),
                completed,
                messagesFrom(replayed),
                toolInvocationsFrom(replayed),
                orderAttachmentsFrom(replayed),
                escalationFrom(replayed),
                List.of());
    }

    private static List<EvaluationTrace.Message> messagesFrom(ConversationState conversation) {
        return conversation.messages().stream()
                .map(message -> new EvaluationTrace.Message(message.role(), message.content()))
                .toList();
    }

    private static List<EvaluationTrace.ToolInvocation> toolInvocationsFrom(
            ConversationState conversation) {
        return conversation.toolCalls().stream()
                .map(call -> new EvaluationTrace.ToolInvocation(
                        call.callId(), call.name(), call.arguments(), call.output()))
                .toList();
    }

    private static List<EvaluationTrace.OrderAttachment> orderAttachmentsFrom(
            ConversationState conversation) {
        return conversation.orderAttachments().stream()
                .map(attachment -> new EvaluationTrace.OrderAttachment(
                        attachment.assistantMessageNumber(),
                        attachment.callId(),
                        attachment.orderNumber(),
                        attachment.status(),
                        attachment.trackingNumber(),
                        attachment.trackingUrl(),
                        attachment.productSkus()))
                .toList();
    }

    private static EvaluationTrace.Escalation escalationFrom(ConversationState conversation) {
        if (conversation.escalation() == null) {
            return null;
        }
        return new EvaluationTrace.Escalation(
                conversation.escalation().callId(),
                conversation.escalation().reason(),
                conversation.escalation().escalatedAt().toString());
    }

    private static Path createRunDirectory() throws Exception {
        String runId = DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss")
                .withZone(ZoneOffset.UTC)
                .format(Instant.now());
        Path directory = Path.of("eval-logs", runId);
        Files.createDirectories(directory);
        return directory;
    }

    private static EvaluationTrace failedTrace(
            EvaluationScenario scenario, String agentModel, Exception exception) {
        return new EvaluationTrace(
                scenario.name(),
                scenario.objective(),
                "unknown",
                scenario.customerEmail(),
                "unknown",
                scenario.currentTimeOverride(),
                scenario.personaOverride() == null
                        ? com.sierraoutfitters.agent.chat.PersonaConfiguration.DEFAULT
                        : scenario.personaOverride(),
                AgentBehaviorLoader.load(),
                agentModel,
                Instant.now().toString(),
                false,
                List.of(),
                List.of(),
                List.of(),
                null,
                List.of(new EvaluationTrace.CheckResult(
                        "harness-error", false, exception.getClass().getSimpleName() + ": "
                        + exception.getMessage())));
    }

    private static String fallbackReview(List<EvaluationTrace> traces, Exception exception) {
        StringBuilder review = new StringBuilder();
        review.append("# Evaluation review unavailable\n\n")
                .append("The model reviewer failed after retries: ")
                .append(exception.getClass().getSimpleName())
                .append(". Raw traces and deterministic checks are still valid.\n\n")
                .append("## Failed deterministic checks\n\n");
        traces.forEach(trace -> trace.checks().stream()
                .filter(check -> !check.passed())
                .forEach(check -> review
                        .append("- **")
                        .append(trace.scenario())
                        .append(" / ")
                        .append(check.name())
                        .append(":** ")
                        .append(check.detail())
                        .append('\n')));
        return review.toString();
    }
}

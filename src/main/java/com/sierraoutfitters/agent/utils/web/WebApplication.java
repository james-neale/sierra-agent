package com.sierraoutfitters.agent.utils.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.chat.ConversationRepository;
import com.sierraoutfitters.agent.chat.ConversationClosedException;
import com.sierraoutfitters.agent.chat.AgentBehavior;
import com.sierraoutfitters.agent.chat.ConversationState;
import com.sierraoutfitters.agent.chat.OpenAiResponsesClient;
import com.sierraoutfitters.agent.chat.PersistedToolCallRecorder;
import com.sierraoutfitters.agent.chat.PersonaConfiguration;
import com.sierraoutfitters.agent.chat.SierraAgent;
import com.sierraoutfitters.agent.utils.config.ApiKeyLoader;
import com.sierraoutfitters.agent.utils.config.AgentBehaviorLoader;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.utils.console.CustomerSelector;
import com.sierraoutfitters.agent.utils.db.DatabaseConfig;
import com.sierraoutfitters.agent.utils.db.JdbcEventStore;
import com.sierraoutfitters.agent.tools.CustomerServiceToolSet;
import com.sierraoutfitters.agent.world.WorldState;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;

public final class WebApplication {
    private static final int MAX_REQUEST_BYTES = 32_768;
    private static final ZoneId PACIFIC = ZoneId.of("America/Los_Angeles");

    private final ObjectMapper json;
    private final String apiKey;
    private final String model;
    private final WorldState world;
    private final ConversationRepository conversations;
    private final List<CustomerSession> customers;
    private final String demoPassword;
    private final Map<UUID, ReentrantLock> conversationLocks = new ConcurrentHashMap<>();

    private WebApplication(
            ObjectMapper json,
            String apiKey,
            String model,
            WorldState world,
            ConversationRepository conversations,
            String demoPassword) {
        this.json = json;
        this.apiKey = apiKey;
        this.model = model;
        this.world = world;
        this.conversations = conversations;
        this.customers = CustomerSelector.customersIn(world);
        this.demoPassword = demoPassword;
    }

    public static void main(String[] args) throws Exception {
        ObjectMapper json = new ObjectMapper();
        JdbcEventStore eventStore = new JdbcEventStore(DatabaseConfig.fromEnvironment(), json);
        eventStore.initialize();
        List<EventEnvelope> events = eventStore.readAll();
        if (events.isEmpty()) {
            throw new IllegalStateException("The event store is empty. Import snapshot events first.");
        }

        WebApplication application = new WebApplication(
                json,
                ApiKeyLoader.load(json),
                System.getenv().getOrDefault("OPENAI_MODEL", "gpt-4.1-mini"),
                WorldState.fold(events),
                new ConversationRepository(eventStore, AgentBehaviorLoader.load()),
                loadDemoPassword());
        application.start(Integer.parseInt(System.getenv().getOrDefault("PORT", "8080")));
    }

    private static String loadDemoPassword() throws IOException {
        String direct = System.getenv().getOrDefault("SIERRA_DEMO_PASSWORD", "");
        String passwordFile = System.getenv().getOrDefault("SIERRA_DEMO_PASSWORD_FILE", "");
        if (!direct.isBlank() && !passwordFile.isBlank()) {
            throw new IllegalStateException(
                    "Set SIERRA_DEMO_PASSWORD or SIERRA_DEMO_PASSWORD_FILE, not both");
        }
        return passwordFile.isBlank()
                ? direct
                : Files.readString(Path.of(passwordFile), StandardCharsets.UTF_8).trim();
    }

    private void start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        System.out.println("Sierra web application listening on port " + port);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            if (!authorized(exchange)) {
                exchange.getResponseHeaders().set("WWW-Authenticate", "Basic realm=\"Sierra demo\"");
                sendJson(exchange, 401, Map.of("error", "Demo credentials required"));
                return;
            }

            String path = exchange.getRequestURI().getPath();
            if (path.equals("/") || path.equals("/index.html")) {
                sendResource(exchange, "web/index.html", "text/html; charset=utf-8");
            } else if (path.equals("/styles.css")) {
                sendResource(exchange, "web/styles.css", "text/css; charset=utf-8");
            } else if (path.equals("/app.js")) {
                sendResource(exchange, "web/app.js", "text/javascript; charset=utf-8");
            } else if (path.equals("/health")) {
                sendJson(exchange, 200, Map.of("status", "ok", "worldVersion", world.version()));
            } else if (path.startsWith("/api/")) {
                handleApi(exchange, path);
            } else {
                sendJson(exchange, 404, Map.of("error", "Not found"));
            }
        } catch (ConversationClosedException exception) {
            sendJson(exchange, 409, Map.of("error", exception.getMessage()));
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, Map.of("error", exception.getMessage()));
        } catch (Exception exception) {
            exception.printStackTrace(System.err);
            sendJson(exchange, 500, Map.of("error", "The trail got rocky. Please try again."));
        } finally {
            exchange.close();
        }
    }

    private void handleApi(HttpExchange exchange, String path) throws Exception {
        String method = exchange.getRequestMethod();
        if (method.equals("GET") && path.equals("/api/customers")) {
            sendJson(exchange, 200, customers);
            return;
        }
        if (path.equals("/api/conversations")) {
            if (method.equals("GET")) {
                CustomerSession customer = customer(queryParameters(exchange).get("customerEmail"));
                sendJson(exchange, 200, conversations.forCustomer(customer).stream()
                        .map(this::summary)
                        .toList());
                return;
            }
            if (method.equals("POST")) {
                CustomerSession customer = customer(readJson(exchange).path("customerEmail").asText());
                sendJson(exchange, 201, view(conversations.start(customer)));
                return;
            }
        }

        String[] segments = path.split("/");
        if (segments.length >= 4 && segments[1].equals("api")
                && segments[2].equals("conversations")) {
            UUID conversationId = UUID.fromString(segments[3]);
            if (method.equals("GET") && segments.length == 4) {
                ConversationState conversation = conversations.require(conversationId);
                requireOwner(conversation, customer(queryParameters(exchange).get("customerEmail")));
                sendJson(exchange, 200, view(conversation));
                return;
            }
            if (method.equals("POST") && segments.length == 5 && segments[4].equals("messages")) {
                JsonNode body = readJson(exchange);
                CustomerSession customer = customer(body.path("customerEmail").asText());
                String content = body.path("content").asText().trim();
                if (content.isEmpty()) {
                    throw new IllegalArgumentException("Message cannot be empty");
                }
                ReentrantLock lock = conversationLocks.computeIfAbsent(
                        conversationId, ignored -> new ReentrantLock());
                lock.lock();
                try {
                    ConversationState existing = conversations.require(conversationId);
                    requireOwner(existing, customer);
                    OpenAiResponsesClient languageModel = new OpenAiResponsesClient(
                            json,
                            apiKey,
                            model,
                            CustomerServiceToolSet.create(
                                    world,
                                    json,
                                    customer,
                                    existing.currentTimeOverride() == null
                                            ? java.time.Instant.now()
                                            : existing.currentTimeOverride()),
                            new PersistedToolCallRecorder(conversations, conversationId));
                    new SierraAgent(
                            languageModel, customer, conversations, conversationId).reply(content);
                    sendJson(exchange, 200, view(conversations.require(conversationId)));
                } finally {
                    lock.unlock();
                }
                return;
            }
            if (method.equals("PUT") && segments.length == 5 && segments[4].equals("time")) {
                JsonNode body = readJson(exchange);
                CustomerSession customer = customer(body.path("customerEmail").asText());
                ConversationState existing = conversations.require(conversationId);
                requireOwner(existing, customer);

                String pacificLocalTime = body.path("pacificLocalTime").asText().trim();
                ConversationState updated;
                if (pacificLocalTime.isEmpty()) {
                    updated = conversations.clearCurrentTimeOverride(conversationId);
                } else {
                    Instant overriddenTime = LocalDateTime.parse(pacificLocalTime)
                            .atZone(PACIFIC)
                            .toInstant();
                    updated = conversations.overrideCurrentTime(conversationId, overriddenTime);
                }
                sendJson(exchange, 200, view(updated));
                return;
            }
            if (method.equals("PUT") && segments.length == 5 && segments[4].equals("persona")) {
                JsonNode body = readJson(exchange);
                CustomerSession customer = customer(body.path("customerEmail").asText());
                ConversationState existing = conversations.require(conversationId);
                requireOwner(existing, customer);
                PersonaConfiguration persona = new PersonaConfiguration(
                        body.path("name").asText(),
                        body.path("instructions").asText(),
                        body.path("maxResponseCharacters").asInt(
                                PersonaConfiguration.DEFAULT.maxResponseCharacters()),
                        parseClosingQuestionPolicy(body.path("closingQuestionPolicy").asText()),
                        body.path("responseQualityChecksEnabled").asBoolean(true));
                sendJson(exchange, 200, view(conversations.setPersona(conversationId, persona)));
                return;
            }
            if (method.equals("PUT") && segments.length == 5 && segments[4].equals("behavior")) {
                JsonNode body = readJson(exchange);
                CustomerSession customer = customer(body.path("customerEmail").asText());
                ConversationState existing = conversations.require(conversationId);
                requireOwner(existing, customer);
                AgentBehavior behavior = new AgentBehavior(
                        body.path("name").asText(), body.path("instructions").asText());
                sendJson(exchange, 200, view(
                        conversations.setAgentBehavior(conversationId, behavior)));
                return;
            }
        }
        sendJson(exchange, 405, Map.of("error", "Method not allowed"));
    }

    private CustomerSession customer(String email) {
        return customers.stream()
                .filter(candidate -> candidate.email().equalsIgnoreCase(email == null ? "" : email))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown customer"));
    }

    private static void requireOwner(
            ConversationState conversation, CustomerSession customer) {
        if (!conversation.customer().email().equalsIgnoreCase(customer.email())) {
            throw new IllegalArgumentException("Conversation does not belong to selected customer");
        }
    }

    private Map<String, Object> summary(ConversationState conversation) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("conversationId", conversation.conversationId());
        summary.put("startedAt", conversation.startedAt().toString());
        summary.put("messageCount", conversation.messages().size());
        summary.put("toolCallCount", conversation.toolCalls().size());
        summary.put("currentTimeOverride", conversation.currentTimeOverride() == null
                ? null
                : conversation.currentTimeOverride().toString());
        summary.put("pacificTimeOverride", conversation.currentTimeOverride() == null
                ? null
                : conversation.currentTimeOverride().atZone(PACIFIC).toLocalDateTime().toString());
        summary.put("persona", conversation.persona());
        summary.put("agentBehavior", conversation.agentBehavior());
        summary.put("escalation", conversation.escalation());
        return summary;
    }

    private Map<String, Object> view(ConversationState conversation) {
        Map<String, Object> view = new LinkedHashMap<>(summary(conversation));
        view.put("customer", conversation.customer());
        view.put("messages", conversation.messages());
        view.put("toolCalls", conversation.toolCalls());
        view.put("orderAttachments", conversation.orderAttachments());
        view.put("qualityChecks", conversation.qualityChecks());
        view.put("adversaryChecks", conversation.adversaryChecks());
        return view;
    }

    private static PersonaConfiguration.ClosingQuestionPolicy parseClosingQuestionPolicy(
            String value) {
        if (value == null || value.isBlank()) {
            return PersonaConfiguration.DEFAULT.closingQuestionPolicy();
        }
        try {
            return PersonaConfiguration.ClosingQuestionPolicy.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Closing question policy must be OPTIONAL, REQUIRED, or FORBIDDEN");
        }
    }

    private JsonNode readJson(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (body.length > MAX_REQUEST_BYTES) {
            throw new IllegalArgumentException("Request body is too large");
        }
        return json.readTree(body);
    }

    private Map<String, String> queryParameters(HttpExchange exchange) {
        Map<String, String> parameters = new LinkedHashMap<>();
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || query.isBlank()) {
            return parameters;
        }
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            parameters.put(decode(parts[0]), parts.length == 2 ? decode(parts[1]) : "");
        }
        return parameters;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private boolean authorized(HttpExchange exchange) {
        if (demoPassword.isBlank()) {
            return true;
        }
        String supplied = exchange.getRequestHeaders().getFirst("Authorization");
        String expected = "Basic " + Base64.getEncoder().encodeToString(
                ("sierra:" + demoPassword).getBytes(StandardCharsets.UTF_8));
        return supplied != null && MessageDigest.isEqual(
                supplied.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }

    private void sendResource(HttpExchange exchange, String resource, String contentType)
            throws IOException {
        try (InputStream input = WebApplication.class.getClassLoader().getResourceAsStream(resource)) {
            if (input == null) {
                sendJson(exchange, 404, Map.of("error", "Resource not found"));
                return;
            }
            byte[] body = input.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    private void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] body = json.writeValueAsBytes(value);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}

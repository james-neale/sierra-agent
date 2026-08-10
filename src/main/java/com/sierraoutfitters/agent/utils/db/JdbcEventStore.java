package com.sierraoutfitters.agent.utils.db;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.events.CustomerOrderImported;
import com.sierraoutfitters.agent.events.ConversationStarted;
import com.sierraoutfitters.agent.events.CustomerMessageReceived;
import com.sierraoutfitters.agent.events.AgentMessageProduced;
import com.sierraoutfitters.agent.events.ToolCallRequested;
import com.sierraoutfitters.agent.events.ToolCallCompleted;
import com.sierraoutfitters.agent.events.ConversationTimeOverridden;
import com.sierraoutfitters.agent.events.ConversationTimeOverrideCleared;
import com.sierraoutfitters.agent.events.ConversationPersonaSet;
import com.sierraoutfitters.agent.events.ConversationEscalated;
import com.sierraoutfitters.agent.events.ConversationAgentBehaviorSet;
import com.sierraoutfitters.agent.events.AdversaryCheckCompleted;
import com.sierraoutfitters.agent.events.OrderAttachmentProduced;
import com.sierraoutfitters.agent.events.ResponseQualityChecked;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.events.EventToAppend;
import com.sierraoutfitters.agent.events.EventStore;
import com.sierraoutfitters.agent.events.ProductImported;
import com.sierraoutfitters.agent.events.WorldEvent;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class JdbcEventStore implements EventStore {
    private static final String ORDER_IMPORTED = "customer-order-imported.v1";
    private static final String PRODUCT_IMPORTED = "product-imported.v1";
    private static final String CONVERSATION_STARTED = "conversation-started.v1";
    private static final String CUSTOMER_MESSAGE_RECEIVED = "customer-message-received.v1";
    private static final String AGENT_MESSAGE_PRODUCED = "agent-message-produced.v1";
    private static final String TOOL_CALL_REQUESTED = "tool-call-requested.v1";
    private static final String TOOL_CALL_COMPLETED = "tool-call-completed.v1";
    private static final String CONVERSATION_TIME_OVERRIDDEN = "conversation-time-overridden.v1";
    private static final String CONVERSATION_TIME_OVERRIDE_CLEARED =
            "conversation-time-override-cleared.v1";
    private static final String CONVERSATION_PERSONA_SET = "conversation-persona-set.v1";
    private static final String RESPONSE_QUALITY_CHECKED = "response-quality-checked.v1";
    private static final String ADVERSARY_CHECK_COMPLETED = "adversary-check-completed.v1";
    private static final String ORDER_ATTACHMENT_PRODUCED = "order-attachment-produced.v1";
    private static final String CONVERSATION_ESCALATED = "conversation-escalated.v1";
    private static final String CONVERSATION_AGENT_BEHAVIOR_SET =
            "conversation-agent-behavior-set.v1";

    private final DatabaseConfig config;
    private final ObjectMapper json;

    public JdbcEventStore(DatabaseConfig config, ObjectMapper json) {
        this.config = config;
        this.json = json;
    }

    @Override
    public void initialize() throws SQLException {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS world_events (
                        sequence BIGINT PRIMARY KEY,
                        event_id UUID NOT NULL UNIQUE,
                        event_type TEXT NOT NULL,
                        payload JSONB NOT NULL,
                        recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
        }
    }

    @Override
    public int appendAll(List<EventToAppend> events) throws SQLException {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                lockEventStream(connection);
                long sequence = currentSequence(connection);
                int appended = 0;
                for (EventToAppend candidate : events) {
                    if (contains(connection, candidate)) {
                        continue;
                    }
                    insert(connection, ++sequence, candidate);
                    appended++;
                }
                connection.commit();
                return appended;
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            }
        }
    }

    @Override
    public List<EventEnvelope> readAll() throws SQLException {
        String sql = """
                SELECT sequence, event_id, event_type, payload, recorded_at
                FROM world_events
                ORDER BY sequence
                """;
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            List<EventEnvelope> events = new ArrayList<>();
            while (rows.next()) {
                events.add(new EventEnvelope(
                        rows.getLong("sequence"),
                        rows.getObject("event_id", java.util.UUID.class),
                        rows.getTimestamp("recorded_at").toInstant(),
                        deserialize(rows.getString("event_type"), rows.getString("payload"))));
            }
            return List.copyOf(events);
        }
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(config.url(), config.user(), config.password());
    }

    private static void lockEventStream(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("LOCK TABLE world_events IN EXCLUSIVE MODE");
        }
    }

    private static long currentSequence(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COALESCE(MAX(sequence), 0) FROM world_events")) {
            result.next();
            return result.getLong(1);
        }
    }

    private static boolean contains(Connection connection, EventToAppend event) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM world_events WHERE event_id = ?")) {
            statement.setObject(1, event.eventId());
            return statement.executeQuery().next();
        }
    }

    private void insert(Connection connection, long sequence, EventToAppend candidate) throws SQLException {
        String sql = """
                INSERT INTO world_events (sequence, event_id, event_type, payload)
                VALUES (?, ?, ?, CAST(? AS JSONB))
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, sequence);
            statement.setObject(2, candidate.eventId());
            statement.setString(3, typeOf(candidate.event()));
            statement.setString(4, serialize(candidate.event()));
            statement.executeUpdate();
        }
    }

    private static String typeOf(WorldEvent event) {
        return switch (event) {
            case CustomerOrderImported ignored -> ORDER_IMPORTED;
            case ProductImported ignored -> PRODUCT_IMPORTED;
            case ConversationStarted ignored -> CONVERSATION_STARTED;
            case CustomerMessageReceived ignored -> CUSTOMER_MESSAGE_RECEIVED;
            case AgentMessageProduced ignored -> AGENT_MESSAGE_PRODUCED;
            case ToolCallRequested ignored -> TOOL_CALL_REQUESTED;
            case ToolCallCompleted ignored -> TOOL_CALL_COMPLETED;
            case ConversationTimeOverridden ignored -> CONVERSATION_TIME_OVERRIDDEN;
            case ConversationTimeOverrideCleared ignored -> CONVERSATION_TIME_OVERRIDE_CLEARED;
            case ConversationPersonaSet ignored -> CONVERSATION_PERSONA_SET;
            case ResponseQualityChecked ignored -> RESPONSE_QUALITY_CHECKED;
            case AdversaryCheckCompleted ignored -> ADVERSARY_CHECK_COMPLETED;
            case OrderAttachmentProduced ignored -> ORDER_ATTACHMENT_PRODUCED;
            case ConversationEscalated ignored -> CONVERSATION_ESCALATED;
            case ConversationAgentBehaviorSet ignored -> CONVERSATION_AGENT_BEHAVIOR_SET;
        };
    }

    private String serialize(WorldEvent event) throws SQLException {
        try {
            return json.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new SQLException("Could not serialize event " + event.getClass().getSimpleName(), exception);
        }
    }

    private WorldEvent deserialize(String eventType, String payload) throws SQLException {
        try {
            return switch (eventType) {
                case ORDER_IMPORTED -> json.readValue(payload, CustomerOrderImported.class);
                case PRODUCT_IMPORTED -> json.readValue(payload, ProductImported.class);
                case CONVERSATION_STARTED -> json.readValue(payload, ConversationStarted.class);
                case CUSTOMER_MESSAGE_RECEIVED -> json.readValue(payload, CustomerMessageReceived.class);
                case AGENT_MESSAGE_PRODUCED -> json.readValue(payload, AgentMessageProduced.class);
                case TOOL_CALL_REQUESTED -> json.readValue(payload, ToolCallRequested.class);
                case TOOL_CALL_COMPLETED -> json.readValue(payload, ToolCallCompleted.class);
                case CONVERSATION_TIME_OVERRIDDEN ->
                        json.readValue(payload, ConversationTimeOverridden.class);
                case CONVERSATION_TIME_OVERRIDE_CLEARED ->
                        json.readValue(payload, ConversationTimeOverrideCleared.class);
                case CONVERSATION_PERSONA_SET ->
                        json.readValue(payload, ConversationPersonaSet.class);
                case RESPONSE_QUALITY_CHECKED ->
                        json.readValue(payload, ResponseQualityChecked.class);
                case ADVERSARY_CHECK_COMPLETED ->
                        json.readValue(payload, AdversaryCheckCompleted.class);
                case ORDER_ATTACHMENT_PRODUCED ->
                        json.readValue(payload, OrderAttachmentProduced.class);
                case CONVERSATION_ESCALATED ->
                        json.readValue(payload, ConversationEscalated.class);
                case CONVERSATION_AGENT_BEHAVIOR_SET ->
                        json.readValue(payload, ConversationAgentBehaviorSet.class);
                default -> throw new SQLException("Unknown event type: " + eventType);
            };
        } catch (JsonProcessingException exception) {
            throw new SQLException("Could not deserialize event type " + eventType, exception);
        }
    }
}

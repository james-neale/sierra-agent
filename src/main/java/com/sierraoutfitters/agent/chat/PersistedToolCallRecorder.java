package com.sierraoutfitters.agent.chat;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;

public final class PersistedToolCallRecorder implements ToolCallRecorder {
    private final ConversationRepository conversations;
    private final UUID conversationId;

    public PersistedToolCallRecorder(
            ConversationRepository conversations, UUID conversationId) {
        this.conversations = Objects.requireNonNull(conversations, "conversations");
        this.conversationId = Objects.requireNonNull(conversationId, "conversationId");
    }

    @Override
    public void requested(String callId, String toolName, String arguments) throws IOException {
        try {
            conversations.appendToolCallRequested(
                    conversationId, callId, toolName, arguments);
        } catch (SQLException exception) {
            throw new IOException("Could not persist requested tool call " + callId, exception);
        }
    }

    @Override
    public void completed(String callId, String output) throws IOException {
        try {
            conversations.appendToolCallCompleted(conversationId, callId, output);
        } catch (SQLException exception) {
            throw new IOException("Could not persist completed tool call " + callId, exception);
        }
    }
}

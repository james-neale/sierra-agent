package com.sierraoutfitters.agent.chat;

public final class ConversationClosedException extends IllegalStateException {
    public ConversationClosedException() {
        super("This conversation has been escalated and no longer accepts messages.");
    }
}

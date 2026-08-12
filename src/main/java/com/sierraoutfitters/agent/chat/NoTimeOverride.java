package com.sierraoutfitters.agent.chat;

import java.time.Instant;
import java.util.Optional;

public final class NoTimeOverride implements ConversationTime {
    public static final NoTimeOverride INSTANCE = new NoTimeOverride();

    private NoTimeOverride() {}

    @Override
    public Instant currentTime() {
        return Instant.now();
    }

    @Override
    public Optional<Instant> override() {
        return Optional.empty();
    }
}

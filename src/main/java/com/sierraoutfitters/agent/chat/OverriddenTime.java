package com.sierraoutfitters.agent.chat;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record OverriddenTime(Instant currentTime) implements ConversationTime {
    public OverriddenTime {
        Objects.requireNonNull(currentTime, "currentTime");
    }

    @Override
    public Optional<Instant> override() {
        return Optional.of(currentTime);
    }
}

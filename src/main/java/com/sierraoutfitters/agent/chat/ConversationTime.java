package com.sierraoutfitters.agent.chat;

import java.time.Instant;
import java.util.Optional;

public sealed interface ConversationTime permits NoTimeOverride, OverriddenTime {
    Instant currentTime();

    Optional<Instant> override();
}

package com.sierraoutfitters.agent.events;

public sealed interface WorldEvent permits CustomerOrderImported, ProductImported, ConversationEvent {
}

package com.sierraoutfitters.agent.tools;

import java.util.List;
import java.util.Optional;

public sealed interface ToolResult permits
        EarlyRisersResult,
        EscalationResult,
        OrderListResult,
        OrderLookupResult,
        ProductSearchResult,
        ToolErrorResult {

    default List<OrderSummary> orderSummaries() {
        return List.of();
    }

    default Optional<EscalationResult> escalation() {
        return Optional.empty();
    }
}

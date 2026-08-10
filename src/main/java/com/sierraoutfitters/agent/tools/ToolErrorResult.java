package com.sierraoutfitters.agent.tools;

import java.util.Objects;

public record ToolErrorResult(String error) implements ToolResult {
    public ToolErrorResult {
        Objects.requireNonNull(error, "error");
    }
}

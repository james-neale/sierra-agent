package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public interface AgentTool {
    String name();

    String description();

    ObjectNode parameters();

    ToolResult execute(JsonNode arguments);
}

package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class EscalateToHumanTool implements AgentTool {
    private final ObjectMapper json;

    public EscalateToHumanTool(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public String name() {
        return "escalate_to_human";
    }

    @Override
    public String description() {
        return "End this automated conversation and hand it to a human support specialist. "
                + "Use only when the customer explicitly requests a human, the request is outside "
                + "the available tools, or the issue cannot be safely resolved by this agent. "
                + "This action is terminal and no later customer messages will be accepted.";
    }

    @Override
    public ObjectNode parameters() {
        ObjectNode schema = json.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties")
                .putObject("reason")
                .put("type", "string")
                .put("description", "A concise operational reason for the human handoff.");
        schema.putArray("required").add("reason");
        schema.put("additionalProperties", false);
        return schema;
    }

    @Override
    public EscalationResult execute(JsonNode arguments) {
        return EscalationResult.requested(arguments.path("reason").asText(""));
    }
}

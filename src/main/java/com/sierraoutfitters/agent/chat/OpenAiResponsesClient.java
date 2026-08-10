package com.sierraoutfitters.agent.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sierraoutfitters.agent.tools.AgentTool;
import com.sierraoutfitters.agent.tools.ToolErrorResult;
import com.sierraoutfitters.agent.tools.ToolResult;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OpenAiResponsesClient implements LanguageModel {
    private static final URI RESPONSES_URI = URI.create("https://api.openai.com/v1/responses");
    private static final int MAX_TOOL_ROUNDS = 5;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);

    private final HttpClient http;
    private final ObjectMapper json;
    private final String apiKey;
    private final String model;
    private final Map<String, AgentTool> tools;
    private final ToolCallRecorder toolCalls;

    public OpenAiResponsesClient(
            ObjectMapper json, String apiKey, String model, List<AgentTool> tools) {
        this(json, apiKey, model, tools, ToolCallRecorder.NONE);
    }

    public OpenAiResponsesClient(
            ObjectMapper json,
            String apiKey,
            String model,
            List<AgentTool> tools,
            ToolCallRecorder toolCalls) {
        this.http = HttpClient.newHttpClient();
        this.json = json;
        this.apiKey = apiKey;
        this.model = model;
        this.tools = indexTools(tools);
        this.toolCalls = toolCalls;
    }

    @Override
    public Response respond(String instructions, List<ChatMessage> conversation)
            throws IOException, InterruptedException {
        ArrayNode input = json.createArrayNode();
        List<ToolExecution> executions = new ArrayList<>();
        for (ChatMessage message : conversation) {
            ObjectNode item = input.addObject();
            item.put("role", message.role());
            item.put("content", message.content());
        }

        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            JsonNode response = send(instructions, input);
            List<JsonNode> calls = functionCalls(response);
            if (calls.isEmpty()) {
                return new Response(extractOutputText(response), executions);
            }

            response.path("output").forEach(item -> input.add(item.deepCopy()));
            for (JsonNode call : calls) {
                String callId = call.path("call_id").asText();
                String toolName = call.path("name").asText();
                String arguments = call.path("arguments").asText("{}");
                toolCalls.requested(callId, toolName, arguments);
                ToolResult result = execute(call);
                executions.add(new ToolExecution(callId, toolName, result));
                String serializedResult = json.writeValueAsString(result);
                toolCalls.completed(callId, serializedResult);
                if (result.escalation().isPresent()) {
                    return new Response("", executions);
                }

                ObjectNode output = input.addObject();
                output.put("type", "function_call_output");
                output.put("call_id", callId);
                output.put("output", serializedResult);
            }
        }
        throw new IOException("OpenAI exceeded the maximum of " + MAX_TOOL_ROUNDS + " tool rounds");
    }

    private JsonNode send(String instructions, ArrayNode input)
            throws IOException, InterruptedException {
        ObjectNode body = json.createObjectNode();
        body.put("model", model);
        body.put("instructions", instructions);
        body.set("input", input);
        if (!tools.isEmpty()) {
            ArrayNode definitions = body.putArray("tools");
            for (AgentTool tool : tools.values()) {
                ObjectNode definition = definitions.addObject();
                definition.put("type", "function");
                definition.put("name", tool.name());
                definition.put("description", tool.description());
                definition.set("parameters", tool.parameters());
                definition.put("strict", true);
            }
        }

        HttpRequest request = HttpRequest.newBuilder(RESPONSES_URI)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .timeout(REQUEST_TIMEOUT)
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();

        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("OpenAI API returned HTTP " + response.statusCode() + ": " + response.body());
        }
        return json.readTree(response.body());
    }

    private List<JsonNode> functionCalls(JsonNode response) {
        List<JsonNode> calls = new ArrayList<>();
        for (JsonNode output : response.path("output")) {
            if ("function_call".equals(output.path("type").asText())) {
                calls.add(output);
            }
        }
        return List.copyOf(calls);
    }

    private ToolResult execute(JsonNode call) {
        String name = call.path("name").asText();
        AgentTool tool = tools.get(name);
        if (tool == null) {
            return new ToolErrorResult("Unknown tool: " + name);
        }
        try {
            return tool.execute(json.readTree(call.path("arguments").asText("{}")));
        } catch (Exception exception) {
            return new ToolErrorResult("Tool arguments were invalid: " + exception.getMessage());
        }
    }

    private static Map<String, AgentTool> indexTools(List<AgentTool> tools) {
        Map<String, AgentTool> indexed = new LinkedHashMap<>();
        for (AgentTool tool : tools) {
            if (indexed.putIfAbsent(tool.name(), tool) != null) {
                throw new IllegalArgumentException("Duplicate tool name: " + tool.name());
            }
        }
        return Collections.unmodifiableMap(new LinkedHashMap<>(indexed));
    }

    static String extractOutputText(JsonNode response) throws IOException {
        StringBuilder text = new StringBuilder();
        for (JsonNode output : response.path("output")) {
            if (!"message".equals(output.path("type").asText())) {
                continue;
            }
            for (JsonNode content : output.path("content")) {
                if ("output_text".equals(content.path("type").asText())) {
                    if (!text.isEmpty()) {
                        text.append('\n');
                    }
                    text.append(content.path("text").asText());
                }
            }
        }
        if (text.isEmpty()) {
            throw new IOException("OpenAI response did not contain output text");
        }
        return text.toString();
    }
}

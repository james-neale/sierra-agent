package com.sierraoutfitters.agent.chat;

import com.sierraoutfitters.agent.tools.ToolResult;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

public interface LanguageModel {
    Response respond(String instructions, List<ChatMessage> conversation)
            throws IOException, InterruptedException;

    record Response(String text, List<ToolExecution> toolExecutions) {
        public Response {
            Objects.requireNonNull(text, "text");
            toolExecutions = List.copyOf(toolExecutions);
        }

        public static Response text(String text) {
            return new Response(text, List.of());
        }
    }

    record ToolExecution(String callId, String toolName, ToolResult result) {
        public ToolExecution {
            Objects.requireNonNull(callId, "callId");
            Objects.requireNonNull(toolName, "toolName");
            Objects.requireNonNull(result, "result");
        }
    }
}

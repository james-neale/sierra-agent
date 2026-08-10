package com.sierraoutfitters.agent.chat;

import java.io.IOException;

public interface ToolCallRecorder {
    ToolCallRecorder NONE = new ToolCallRecorder() {
        @Override
        public void requested(String callId, String toolName, String arguments) {}

        @Override
        public void completed(String callId, String output) {}
    };

    void requested(String callId, String toolName, String arguments) throws IOException;

    void completed(String callId, String output) throws IOException;
}

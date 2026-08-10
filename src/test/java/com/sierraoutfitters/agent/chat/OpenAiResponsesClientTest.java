package com.sierraoutfitters.agent.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OpenAiResponsesClientTest {
    @Test
    void extractsTextFromAResponse() throws Exception {
        var response = new ObjectMapper().readTree("""
                {
                  "output": [
                    {"type": "reasoning"},
                    {"type": "message", "content": [
                      {"type": "output_text", "text": "Onward into the unknown! 🏔️"}
                    ]}
                  ]
                }
                """);

        assertEquals("Onward into the unknown! 🏔️",
                OpenAiResponsesClient.extractOutputText(response));
    }
}

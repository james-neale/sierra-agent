package com.sierraoutfitters.agent.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.chat.PersonaConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConversationPersonaSetTest {
    @Test
    void oldPersonaEventsFoldWithCurrentQualityPolicyDefaults() throws Exception {
        ConversationPersonaSet event = new ObjectMapper().readValue("""
                {
                  "conversationId": "a404a2f9-54df-45a6-bad5-d8723fa52e4b",
                  "name": "Historical Guide",
                  "instructions": "Be calm and clear."
                }
                """, ConversationPersonaSet.class);

        assertEquals(
                PersonaConfiguration.DEFAULT.maxResponseCharacters(),
                event.maxResponseCharacters());
        assertEquals(
                PersonaConfiguration.ClosingQuestionPolicy.OPTIONAL,
                event.closingQuestionPolicy());
        assertTrue(event.responseQualityChecksEnabled());
    }
}

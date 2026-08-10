package com.sierraoutfitters.agent.events;

import com.sierraoutfitters.agent.chat.PersonaConfiguration;
import com.sierraoutfitters.agent.chat.PersonaConfiguration.ClosingQuestionPolicy;

import java.util.Objects;
import java.util.UUID;

public record ConversationPersonaSet(
        UUID conversationId,
        String name,
        String instructions,
        Integer maxResponseCharacters,
        ClosingQuestionPolicy closingQuestionPolicy,
        Boolean responseQualityChecksEnabled
) implements ConversationEvent {
    public ConversationPersonaSet(UUID conversationId, String name, String instructions) {
        this(conversationId, name, instructions, null, null, null);
    }

    public ConversationPersonaSet {
        Objects.requireNonNull(conversationId, "conversationId");
        PersonaConfiguration defaults = PersonaConfiguration.DEFAULT;
        PersonaConfiguration validated = new PersonaConfiguration(
                name,
                instructions,
                maxResponseCharacters == null
                        ? defaults.maxResponseCharacters()
                        : maxResponseCharacters,
                closingQuestionPolicy == null
                        ? defaults.closingQuestionPolicy()
                        : closingQuestionPolicy,
                responseQualityChecksEnabled == null
                        ? defaults.responseQualityChecksEnabled()
                        : responseQualityChecksEnabled);
        name = validated.name();
        instructions = validated.instructions();
        maxResponseCharacters = validated.maxResponseCharacters();
        closingQuestionPolicy = validated.closingQuestionPolicy();
        responseQualityChecksEnabled = validated.responseQualityChecksEnabled();
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.setPersona(
                name,
                instructions,
                maxResponseCharacters,
                closingQuestionPolicy,
                responseQualityChecksEnabled);
    }
}

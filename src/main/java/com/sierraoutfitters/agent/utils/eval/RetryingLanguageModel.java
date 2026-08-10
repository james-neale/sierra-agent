package com.sierraoutfitters.agent.utils.eval;

import com.sierraoutfitters.agent.chat.ChatMessage;
import com.sierraoutfitters.agent.chat.LanguageModel;

import java.io.IOException;
import java.util.List;

public final class RetryingLanguageModel implements LanguageModel {
    private static final int MAX_ATTEMPTS = 3;

    private final LanguageModel delegate;

    public RetryingLanguageModel(LanguageModel delegate) {
        this.delegate = delegate;
    }

    @Override
    public Response respond(String instructions, List<ChatMessage> conversation)
            throws IOException, InterruptedException {
        IOException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return delegate.respond(instructions, conversation);
            } catch (IOException exception) {
                lastFailure = exception;
                if (!isRetryable(exception) || attempt == MAX_ATTEMPTS) {
                    throw exception;
                }
                Thread.sleep(500L * attempt);
            }
        }
        throw lastFailure;
    }

    private static boolean isRetryable(IOException exception) {
        String message = exception.getMessage();
        if (message == null) {
            return true;
        }
        return !message.startsWith("OpenAI API returned HTTP 4")
                || message.startsWith("OpenAI API returned HTTP 429");
    }
}

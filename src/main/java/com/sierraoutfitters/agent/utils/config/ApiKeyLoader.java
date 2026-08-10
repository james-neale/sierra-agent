package com.sierraoutfitters.agent.utils.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.json.JsonReadFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ApiKeyLoader {
    private ApiKeyLoader() {}

    public static String load(ObjectMapper json) throws Exception {
        String environmentKey = System.getenv("OPENAI_API_KEY");
        if (environmentKey != null && !environmentKey.isBlank()) {
            return environmentKey;
        }

        Path keyFile = Path.of("api_key.json");
        if (!Files.isRegularFile(keyFile)) {
            throw new IllegalStateException(
                    "Set OPENAI_API_KEY or create api_key.json containing {\"key\":\"...\"}");
        }

        String fileKey;
        try {
            ObjectMapper credentialJson = json.copy()
                    .enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS.mappedFeature());
            fileKey = credentialJson.readTree(keyFile.toFile())
                    .path("key")
                    .asText()
                    .replaceAll("\\s+", "");
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(
                    "api_key.json is not valid JSON; expected {\"key\":\"...\"}", exception);
        }
        if (fileKey.isBlank()) {
            throw new IllegalStateException(
                    "api_key.json must contain a non-empty string field named 'key'");
        }
        return fileKey;
    }
}

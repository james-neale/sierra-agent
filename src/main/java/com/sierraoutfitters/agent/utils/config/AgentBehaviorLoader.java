package com.sierraoutfitters.agent.utils.config;

import com.sierraoutfitters.agent.chat.AgentBehavior;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class AgentBehaviorLoader {
    private static final String DEFAULT_RESOURCE = "/agent-behavior.txt";

    private AgentBehaviorLoader() {}

    public static AgentBehavior load() {
        String configuredPath = System.getenv().getOrDefault(
                "SIERRA_AGENT_BEHAVIOR_FILE", "").trim();
        String name = System.getenv().getOrDefault(
                "SIERRA_AGENT_BEHAVIOR_NAME", "sierra-customer-service-v1");
        try {
            String instructions = configuredPath.isEmpty()
                    ? readDefaultResource()
                    : Files.readString(Path.of(configuredPath), StandardCharsets.UTF_8);
            return new AgentBehavior(name, instructions);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not load agent behavior configuration", exception);
        }
    }

    private static String readDefaultResource() throws IOException {
        try (InputStream resource = AgentBehaviorLoader.class.getResourceAsStream(DEFAULT_RESOURCE)) {
            if (resource == null) {
                throw new IOException("Missing classpath resource " + DEFAULT_RESOURCE);
            }
            return new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

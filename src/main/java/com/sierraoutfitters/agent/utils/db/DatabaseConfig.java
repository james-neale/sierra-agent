package com.sierraoutfitters.agent.utils.db;

public record DatabaseConfig(String url, String user, String password) {
    public static DatabaseConfig fromEnvironment() {
        return new DatabaseConfig(
                System.getenv().getOrDefault("SIERRA_DB_URL", "jdbc:postgresql://127.0.0.1:5433/sierra"),
                System.getenv().getOrDefault("SIERRA_DB_USER", "sierra"),
                System.getenv().getOrDefault("SIERRA_DB_PASSWORD", "sierra"));
    }
}

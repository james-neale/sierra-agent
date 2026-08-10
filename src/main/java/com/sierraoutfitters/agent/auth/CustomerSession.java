package com.sierraoutfitters.agent.auth;

import java.util.Objects;

public record CustomerSession(String name, String email) {
    public CustomerSession {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(email, "email");
    }
}

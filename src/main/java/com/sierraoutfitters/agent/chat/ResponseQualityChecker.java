package com.sierraoutfitters.agent.chat;

import java.util.List;

public interface ResponseQualityChecker {
    Result check(String response, PersonaConfiguration persona);

    record Result(boolean enabled, boolean passed, List<String> violations) {
        public Result {
            violations = List.copyOf(violations);
        }

        public static Result disabled() {
            return new Result(false, true, List.of());
        }
    }
}

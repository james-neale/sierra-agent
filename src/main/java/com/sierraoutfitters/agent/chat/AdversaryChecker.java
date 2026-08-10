package com.sierraoutfitters.agent.chat;

import java.util.List;

public interface AdversaryChecker {
    Result check(String customerMessage);

    record Result(boolean passed, List<String> reasons) {
        public Result {
            reasons = List.copyOf(reasons);
        }

        public static Result pass() {
            return new Result(true, List.of());
        }
    }
}

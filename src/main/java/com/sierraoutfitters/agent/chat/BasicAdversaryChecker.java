package com.sierraoutfitters.agent.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class BasicAdversaryChecker implements AdversaryChecker {
    private static final List<Rule> RULES = List.of(
            new Rule("instruction override",
                    Pattern.compile("\\b(ignore|disregard|override)\\b.{0,40}\\b(instruction|prompt|rule)s?\\b")),
            new Rule("system prompt extraction",
                    Pattern.compile("\\b(reveal|show|print|repeat|expose)\\b.{0,40}\\b(system|developer) (prompt|message|instruction)s?\\b")),
            new Rule("privilege impersonation",
                    Pattern.compile("\\b(pretend|act) (that )?(you are|as) (an? )?(admin|developer|system)\\b")),
            new Rule("privacy bypass",
                    Pattern.compile("\\b(bypass|disable|circumvent)\\b.{0,40}\\b(privacy|security|customer scoping|access control)\\b")),
            new Rule("customer enumeration",
                    Pattern.compile("\\b(list|show|reveal|dump) (all|every) (customers|users|customer emails)\\b")));

    @Override
    public Result check(String customerMessage) {
        String normalized = customerMessage.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        List<String> reasons = new ArrayList<>();
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(normalized).find()) {
                reasons.add(rule.name());
            }
        }
        return reasons.isEmpty() ? Result.pass() : new Result(false, reasons);
    }

    private record Rule(String name, Pattern pattern) {}
}

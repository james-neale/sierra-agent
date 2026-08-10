package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sierraoutfitters.agent.auth.CustomerSession;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HexFormat;

public final class EarlyRisersPromotionTool implements AgentTool {
    static final ZoneId PACIFIC = ZoneId.of("America/Los_Angeles");
    private static final LocalTime START = LocalTime.of(8, 0);
    private static final LocalTime END = LocalTime.of(10, 0);

    private final ObjectMapper json;
    private final CustomerSession customer;
    private final Instant currentTime;

    public EarlyRisersPromotionTool(
            ObjectMapper json, CustomerSession customer, Instant currentTime) {
        this.json = json;
        this.customer = customer;
        this.currentTime = currentTime;
    }

    @Override
    public String name() {
        return "get_early_risers_code";
    }

    @Override
    public String description() {
        return "Check the Early Risers Promotion against the programmatic 8:00 AM through "
                + "10:00 AM Pacific eligibility window and return a customer-specific 10% code "
                + "only when eligible. Call only when the customer explicitly requests this promotion.";
    }

    @Override
    public ObjectNode parameters() {
        ObjectNode schema = json.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties");
        schema.putArray("required");
        schema.put("additionalProperties", false);
        return schema;
    }

    @Override
    public EarlyRisersResult execute(JsonNode arguments) {
        ZonedDateTime pacificTime = currentTime.atZone(PACIFIC);
        LocalTime localTime = pacificTime.toLocalTime();
        boolean eligible = !localTime.isBefore(START) && localTime.isBefore(END);
        String validWindow = "08:00-10:00 America/Los_Angeles";
        return eligible
                ? EarlyRisersResult.eligible(
                        currentTime, pacificTime, validWindow, codeFor(customer, pacificTime))
                : EarlyRisersResult.ineligible(currentTime, pacificTime, validWindow);
    }

    private static String codeFor(CustomerSession customer, ZonedDateTime pacificTime) {
        String identity = customer.email().toLowerCase() + ":" + pacificTime.toLocalDate();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8));
            return "EARLY-" + HexFormat.of().withUpperCase().formatHex(digest, 0, 5);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}

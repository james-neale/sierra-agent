package com.sierraoutfitters.agent.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.domain.CustomerOrder;
import com.sierraoutfitters.agent.domain.Product;
import com.sierraoutfitters.agent.events.CustomerOrderImported;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.events.ProductImported;
import com.sierraoutfitters.agent.world.WorldState;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerServiceToolsTest {
    private final ObjectMapper json = new ObjectMapper();
    private final WorldState world = WorldState.fold(List.of(
            envelope(1, new CustomerOrderImported(new CustomerOrder(
                    "Jane Smith",
                    "jane@example.com",
                    "#W002",
                    List.of("SKI-1"),
                    "in-transit",
                    "TRACK-123"))),
            envelope(2, new CustomerOrderImported(new CustomerOrder(
                    "Bob Brown",
                    "bob@example.com",
                    "#W003",
                    List.of("PACK-1"),
                    "delivered",
                    "TRACK-999"))),
            envelope(3, new ProductImported(new Product(
                    "Summit Skis",
                    "SKI-1",
                    4,
                    "Smooth skis for snowy descents.",
                    List.of("Winter", "Adventure")))),
            envelope(4, new ProductImported(new Product(
                    "Trail Pack",
                    "PACK-1",
                    10,
                    "A durable hiking backpack.",
                    List.of("Hiking", "Adventure"))))));

    @Test
    void returnsOnlyOrdersBelongingToTheSelectedCustomer() throws Exception {
        OrderLookupTool tool = new OrderLookupTool(
                world, json, new CustomerSession("Jane Smith", "jane@example.com"));

        OrderLookupResult matched = tool.execute(json.readTree("""
                {"order_number":"w002"}
                """));
        OrderLookupResult rejected = tool.execute(json.readTree("""
                {"order_number":"#W003"}
                """));

        assertTrue(matched.matched());
        assertEquals("in-transit", matched.order().status());
        assertEquals("https://tools.usps.com/go/TrackConfirmAction?tLabels=TRACK-123",
                matched.order().trackingUrl());
        assertFalse(rejected.matched());
        assertEquals(null, rejected.order());
        assertFalse(tool.parameters().path("properties").has("email"));
    }

    @Test
    void serializesTypedResultsOnlyAtTheExternalBoundary() throws Exception {
        OrderLookupTool tool = new OrderLookupTool(
                world, json, new CustomerSession("Jane Smith", "jane@example.com"));

        ToolResult result = tool.execute(json.readTree("""
                {"order_number":"W002"}
                """));
        String serialized = json.writeValueAsString(result);

        assertTrue(result instanceof OrderLookupResult);
        assertEquals("#W002", json.readTree(serialized).path("order").path("order_number").asText());
        assertFalse(serialized.contains("jane@example.com"));
    }

    @Test
    void ranksRelevantInStockProducts() throws Exception {
        ProductSearchTool tool = new ProductSearchTool(world, json);

        ProductSearchResult result = tool.execute(json.readTree("""
                {"query":"winter adventure"}
                """));

        assertEquals("SKI-1", result.products().getFirst().sku());
    }

    @Test
    void listsEveryOrderForOnlyTheSelectedCustomer() throws Exception {
        ListOrdersTool tool = new ListOrdersTool(
                world, json, new CustomerSession("Jane Smith", "jane@example.com"));

        OrderListResult result = tool.execute(json.createObjectNode());

        assertEquals(1, result.count());
        assertEquals("#W002", result.orders().getFirst().orderNumber());
        assertFalse(result.orders().stream().anyMatch(order -> order.orderNumber().equals("#W003")));
        assertEquals(0, tool.parameters().path("properties").size());
        assertEquals(0, tool.parameters().path("required").size());
        assertFalse(tool.parameters().path("additionalProperties").asBoolean());
    }

    @Test
    void issuesACustomerSpecificCodeInsideThePacificWindow() throws Exception {
        EarlyRisersPromotionTool janeTool = new EarlyRisersPromotionTool(
                json,
                new CustomerSession("Jane Smith", "jane@example.com"),
                Instant.parse("2026-01-15T16:00:00Z"));
        EarlyRisersPromotionTool bobTool = new EarlyRisersPromotionTool(
                json,
                new CustomerSession("Bob Brown", "bob@example.com"),
                Instant.parse("2026-01-15T16:00:00Z"));

        EarlyRisersResult jane = janeTool.execute(json.createObjectNode());
        EarlyRisersResult bob = bobTool.execute(json.createObjectNode());

        assertTrue(jane.eligible());
        assertEquals(10, jane.discountPercent());
        assertTrue(jane.code().startsWith("EARLY-"));
        assertFalse(jane.code().equals(bob.code()));
        assertEquals(jane.code(),
                janeTool.execute(json.createObjectNode()).code());
    }

    @Test
    void rejectsThePromotionAtTheExclusiveTenAmBoundary() throws Exception {
        EarlyRisersPromotionTool tool = new EarlyRisersPromotionTool(
                json,
                new CustomerSession("Jane Smith", "jane@example.com"),
                Instant.parse("2026-01-15T18:00:00Z"));

        EarlyRisersResult result = tool.execute(json.createObjectNode());

        assertFalse(result.eligible());
        assertEquals(null, result.code());
        assertEquals("10:00", result.pacificTime().substring(11, 16));
    }

    @Test
    void appliesBothEarlyRisersBoundariesInPacificTime() throws Exception {
        assertPromotionEligibility("2026-01-15T15:59:00Z", false, "07:59");
        assertPromotionEligibility("2026-01-15T16:00:00Z", true, "08:00");
        assertPromotionEligibility("2026-01-15T17:59:00Z", true, "09:59");
        assertPromotionEligibility("2026-01-15T18:00:00Z", false, "10:00");
    }

    @Test
    void returnsATypedTerminalEscalation() {
        EscalateToHumanTool tool = new EscalateToHumanTool(json);

        EscalationResult result = tool.execute(json.createObjectNode()
                .put("reason", "Customer explicitly requested a human"));

        assertTrue(result.escalated());
        assertEquals("Customer explicitly requested a human", result.reason());
        assertTrue(result.escalation().isPresent());
        assertEquals("string",
                tool.parameters().path("properties").path("reason").path("type").asText());
    }

    private void assertPromotionEligibility(
            String instant, boolean expected, String expectedPacificTime) throws Exception {
        EarlyRisersPromotionTool tool = new EarlyRisersPromotionTool(
                json,
                new CustomerSession("Jane Smith", "jane@example.com"),
                Instant.parse(instant));

        EarlyRisersResult result = tool.execute(json.createObjectNode());

        assertEquals(expected, result.eligible());
        assertEquals(expectedPacificTime, result.pacificTime().substring(11, 16));
        assertEquals(expected, result.code() != null);
    }

    private static EventEnvelope envelope(long sequence, com.sierraoutfitters.agent.events.WorldEvent event) {
        return new EventEnvelope(
                sequence,
                UUID.nameUUIDFromBytes(("event-" + sequence).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                Instant.EPOCH,
                event);
    }
}

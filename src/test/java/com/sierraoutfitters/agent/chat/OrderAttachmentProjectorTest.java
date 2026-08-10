package com.sierraoutfitters.agent.chat;

import com.sierraoutfitters.agent.tools.OrderLookupResult;
import com.sierraoutfitters.agent.tools.OrderSummary;
import com.sierraoutfitters.agent.tools.ProductSearchResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderAttachmentProjectorTest {
    private final OrderAttachmentProjector projector = new OrderAttachmentProjector();

    @Test
    void derivesAnAttachmentOnlyFromMatchedToolOutput() {
        List<OrderAttachmentProjector.OrderAttachment> attachments = projector.from(List.of(
                new LanguageModel.ToolExecution(
                        "matched",
                        "lookup_order",
                        OrderLookupResult.matched(new OrderSummary(
                                "#W002",
                                "in-transit",
                                List.of("SKI-1"),
                                "TRACK-123",
                                "https://example.test/TRACK-123"))),
                new LanguageModel.ToolExecution(
                        "rejected", "lookup_order", OrderLookupResult.notFound())));

        assertEquals(1, attachments.size());
        assertEquals("#W002", attachments.getFirst().orderNumber());
        assertEquals("in-transit", attachments.getFirst().status());
        assertEquals(List.of("SKI-1"), attachments.getFirst().productSkus());
    }

    @Test
    void ignoresResultsWithoutOrderSummaries() {
        assertTrue(projector.from(List.of(
                new LanguageModel.ToolExecution(
                        "product", "search_products", ProductSearchResult.empty("tent"))))
                .isEmpty());
    }
}

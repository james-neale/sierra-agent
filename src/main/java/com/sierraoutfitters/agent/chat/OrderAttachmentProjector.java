package com.sierraoutfitters.agent.chat;

import com.sierraoutfitters.agent.tools.OrderSummary;

import java.util.ArrayList;
import java.util.List;

public final class OrderAttachmentProjector {
    public List<OrderAttachment> from(List<LanguageModel.ToolExecution> executions) {
        List<OrderAttachment> attachments = new ArrayList<>();
        for (LanguageModel.ToolExecution execution : executions) {
            for (OrderSummary order : execution.result().orderSummaries()) {
                attachments.add(order(execution.callId(), order));
            }
        }
        return List.copyOf(attachments);
    }

    private static OrderAttachment order(String callId, OrderSummary order) {
        return new OrderAttachment(
                callId,
                order.orderNumber(),
                order.status(),
                order.trackingNumber(),
                order.trackingUrl(),
                order.productSkus());
    }

    public record OrderAttachment(
            String callId,
            String orderNumber,
            String status,
            String trackingNumber,
            String trackingUrl,
            List<String> productSkus) {
        public OrderAttachment {
            productSkus = List.copyOf(productSkus);
        }
    }
}

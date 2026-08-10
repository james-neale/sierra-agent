package com.sierraoutfitters.agent.events;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record OrderAttachmentProduced(
        UUID conversationId,
        int assistantMessageNumber,
        String callId,
        String orderNumber,
        String status,
        String trackingNumber,
        String trackingUrl,
        List<String> productSkus) implements ConversationEvent {
    public OrderAttachmentProduced {
        Objects.requireNonNull(conversationId, "conversationId");
        Objects.requireNonNull(callId, "callId");
        Objects.requireNonNull(orderNumber, "orderNumber");
        Objects.requireNonNull(status, "status");
        productSkus = List.copyOf(productSkus);
        if (assistantMessageNumber < 1) {
            throw new IllegalArgumentException("Assistant message number must be positive");
        }
    }

    @Override
    public void applyTo(Projection projection, EventEnvelope envelope) {
        projection.produceOrderAttachment(
                assistantMessageNumber,
                callId,
                orderNumber,
                status,
                trackingNumber,
                trackingUrl,
                productSkus);
    }
}

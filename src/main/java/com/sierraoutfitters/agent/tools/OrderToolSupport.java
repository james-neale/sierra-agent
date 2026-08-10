package com.sierraoutfitters.agent.tools;

import com.sierraoutfitters.agent.domain.CustomerOrder;

final class OrderToolSupport {
    private static final String TRACKING_URL =
            "https://tools.usps.com/go/TrackConfirmAction?tLabels=";

    private OrderToolSupport() {}

    static OrderSummary summary(CustomerOrder order) {
        String trackingUrl = order.trackingNumber() == null
                ? null
                : TRACKING_URL + order.trackingNumber();
        return new OrderSummary(
                order.orderNumber(),
                order.status(),
                order.productSkus(),
                order.trackingNumber(),
                trackingUrl);
    }
}

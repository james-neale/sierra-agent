package com.sierraoutfitters.agent.utils.seed;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.domain.CustomerOrder;
import com.sierraoutfitters.agent.domain.Product;
import com.sierraoutfitters.agent.events.CustomerOrderImported;
import com.sierraoutfitters.agent.events.EventToAppend;
import com.sierraoutfitters.agent.events.ProductImported;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SnapshotEventConverter {
    private final ObjectMapper json;

    public SnapshotEventConverter(ObjectMapper json) {
        this.json = json;
    }

    public List<EventToAppend> convert(Path ordersPath, Path catalogPath) throws IOException {
        List<CustomerOrder> orders = json.readValue(
                ordersPath.toFile(), new TypeReference<>() {});
        List<Product> products = json.readValue(
                catalogPath.toFile(), new TypeReference<>() {});

        List<EventToAppend> events = new ArrayList<>(orders.size() + products.size());
        for (CustomerOrder order : orders) {
            events.add(new EventToAppend(
                    stableId("customer-order-imported:" + order.orderNumber()),
                    new CustomerOrderImported(order)));
        }
        for (Product product : products) {
            events.add(new EventToAppend(
                    stableId("product-imported:" + product.sku()),
                    new ProductImported(product)));
        }
        return List.copyOf(events);
    }

    private static UUID stableId(String sourceIdentity) {
        return UUID.nameUUIDFromBytes(sourceIdentity.getBytes(StandardCharsets.UTF_8));
    }
}

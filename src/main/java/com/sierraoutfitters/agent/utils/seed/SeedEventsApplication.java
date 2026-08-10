package com.sierraoutfitters.agent.utils.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.events.EventToAppend;
import com.sierraoutfitters.agent.utils.db.DatabaseConfig;
import com.sierraoutfitters.agent.utils.db.JdbcEventStore;

import java.nio.file.Path;
import java.util.List;

public final class SeedEventsApplication {
    private SeedEventsApplication() {}

    public static void main(String[] args) throws Exception {
        ObjectMapper json = new ObjectMapper();
        List<EventToAppend> events = new SnapshotEventConverter(json).convert(
                Path.of("customer_orders.json"), Path.of("product_catalog.json"));

        JdbcEventStore eventStore = new JdbcEventStore(DatabaseConfig.fromEnvironment(), json);
        eventStore.initialize();
        int appended = eventStore.appendAll(events);

        System.out.printf("Imported %d new events (%d snapshot records examined).%n",
                appended, events.size());
    }
}

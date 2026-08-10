package com.sierraoutfitters.agent.world;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.events.EventToAppend;
import com.sierraoutfitters.agent.utils.seed.SnapshotEventConverter;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorldStateTest {
    @Test
    void foldsSeedDataIntoTheCurrentWorld() throws Exception {
        List<EventEnvelope> events = envelopes(new SnapshotEventConverter(new ObjectMapper()).convert(
                Path.of("customer_orders.json"), Path.of("product_catalog.json")));

        WorldState world = WorldState.fold(events);

        assertEquals(20, world.version());
        assertEquals(10, world.ordersByNumber().size());
        assertEquals("in-transit", world.ordersByNumber().get("#W002").status());
        assertEquals(10, world.productsBySku().size());
        assertEquals(120, world.productsBySku().get("SOBP001").inventory());
    }

    @Test
    void rejectsAnOutOfOrderEvent() throws Exception {
        EventEnvelope first = envelopes(new SnapshotEventConverter(new ObjectMapper()).convert(
                Path.of("customer_orders.json"), Path.of("product_catalog.json"))).getFirst();

        assertThrows(IllegalArgumentException.class,
                () -> new WorldState(10, java.util.Map.of(), java.util.Map.of()).apply(first));
    }

    private static List<EventEnvelope> envelopes(List<EventToAppend> pendingEvents) {
        List<EventEnvelope> envelopes = new ArrayList<>();
        long sequence = 1;
        for (EventToAppend pending : pendingEvents) {
            envelopes.add(new EventEnvelope(
                    sequence++, pending.eventId(), Instant.EPOCH, pending.event()));
        }
        return envelopes;
    }
}

package com.sierraoutfitters.agent.utils.console;

import com.sierraoutfitters.agent.auth.CustomerSession;
import com.sierraoutfitters.agent.domain.CustomerOrder;
import com.sierraoutfitters.agent.events.CustomerOrderImported;
import com.sierraoutfitters.agent.events.EventEnvelope;
import com.sierraoutfitters.agent.world.WorldState;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Scanner;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerSelectorTest {
    @Test
    void selectsAUserDerivedFromTheFoldedOrders() {
        WorldState world = WorldState.fold(List.of(
                envelope(1, "Jane Smith", "jane@example.com", "#W001"),
                envelope(2, "Bob Brown", "bob@example.com", "#W002")));
        Scanner input = new Scanner(new ByteArrayInputStream("2\n".getBytes(StandardCharsets.UTF_8)));
        ByteArrayOutputStream displayed = new ByteArrayOutputStream();

        CustomerSession selected = new CustomerSelector().select(
                world, input, new PrintStream(displayed));

        assertEquals(new CustomerSession("Bob Brown", "bob@example.com"), selected);
        assertTrue(displayed.toString(StandardCharsets.UTF_8).contains("Jane Smith"));
        assertTrue(displayed.toString(StandardCharsets.UTF_8).contains("Bob Brown"));
    }

    private static EventEnvelope envelope(
            long sequence, String name, String email, String orderNumber) {
        CustomerOrder order = new CustomerOrder(
                name, email, orderNumber, List.of(), "delivered", null);
        return new EventEnvelope(
                sequence,
                UUID.nameUUIDFromBytes(("event-" + sequence).getBytes(StandardCharsets.UTF_8)),
                Instant.EPOCH,
                new CustomerOrderImported(order));
    }
}

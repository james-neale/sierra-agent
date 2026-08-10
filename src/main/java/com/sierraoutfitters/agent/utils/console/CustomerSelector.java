package com.sierraoutfitters.agent.utils.console;

import com.sierraoutfitters.agent.auth.CustomerSession;

import com.sierraoutfitters.agent.domain.CustomerOrder;
import com.sierraoutfitters.agent.world.WorldState;

import java.io.PrintStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

public final class CustomerSelector {
    public CustomerSession select(WorldState world, Scanner input, PrintStream output) {
        List<CustomerSession> customers = customersIn(world);
        if (customers.isEmpty()) {
            throw new IllegalStateException("No customers are available in the current world");
        }

        output.println("Select a demo customer:");
        for (int index = 0; index < customers.size(); index++) {
            CustomerSession customer = customers.get(index);
            output.printf("  %d. %s <%s>%n", index + 1, customer.name(), customer.email());
        }

        while (true) {
            output.print("Customer number: ");
            if (!input.hasNextLine()) {
                throw new IllegalStateException("No customer was selected");
            }
            String selection = input.nextLine().trim();
            try {
                int index = Integer.parseInt(selection) - 1;
                if (index >= 0 && index < customers.size()) {
                    return customers.get(index);
                }
            } catch (NumberFormatException ignored) {
                // The common validation message below covers non-numeric input too.
            }
            output.printf("Enter a number from 1 to %d.%n", customers.size());
        }
    }

    public static List<CustomerSession> customersIn(WorldState world) {
        Map<String, CustomerSession> byEmail = new LinkedHashMap<>();
        for (CustomerOrder order : world.ordersByNumber().values()) {
            byEmail.putIfAbsent(
                    order.email().toLowerCase(Locale.ROOT),
                    new CustomerSession(order.customerName(), order.email()));
        }
        return List.copyOf(byEmail.values());
    }
}

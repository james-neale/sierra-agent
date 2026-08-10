package com.sierraoutfitters.agent.utils.console;

import com.sierraoutfitters.agent.chat.ConversationRepository;
import com.sierraoutfitters.agent.chat.ConversationState;

import com.sierraoutfitters.agent.auth.CustomerSession;

import java.io.PrintStream;
import java.sql.SQLException;
import java.util.List;
import java.util.Scanner;

public final class ConversationSelector {
    public ConversationState select(
            ConversationRepository conversations,
            CustomerSession customer,
            Scanner input,
            PrintStream output) throws SQLException {
        List<ConversationState> existing = conversations.forCustomer(customer);
        if (existing.isEmpty()) {
            ConversationState created = conversations.start(customer);
            output.println("Started conversation " + created.conversationId());
            return created;
        }

        output.println("Choose a conversation:");
        output.println("  1. Start a new conversation");
        for (int index = 0; index < existing.size(); index++) {
            ConversationState conversation = existing.get(index);
            output.printf("  %d. Resume %s (%d messages, started %s)%n",
                    index + 2,
                    conversation.conversationId(),
                    conversation.messages().size(),
                    conversation.startedAt());
        }

        while (true) {
            output.print("Selection: ");
            if (!input.hasNextLine()) {
                throw new IllegalStateException("No conversation selection was provided");
            }
            try {
                int selection = Integer.parseInt(input.nextLine().trim());
                if (selection == 1) {
                    return conversations.start(customer);
                }
                int existingIndex = selection - 2;
                if (existingIndex >= 0 && existingIndex < existing.size()) {
                    return existing.get(existingIndex);
                }
            } catch (NumberFormatException ignored) {
                // The common validation message below also covers non-numeric input.
            }
            output.printf("Enter a number from 1 to %d.%n", existing.size() + 1);
        }
    }
}

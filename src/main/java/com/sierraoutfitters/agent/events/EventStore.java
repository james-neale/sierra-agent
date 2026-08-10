package com.sierraoutfitters.agent.events;

import java.sql.SQLException;
import java.util.List;

public interface EventStore {
    void initialize() throws SQLException;

    int appendAll(List<EventToAppend> events) throws SQLException;

    List<EventEnvelope> readAll() throws SQLException;
}

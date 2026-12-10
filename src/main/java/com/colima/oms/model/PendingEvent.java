package com.colima.oms.model;

// An outbox row still waiting to be published
public record PendingEvent(long id, OrderEvent event) {
}

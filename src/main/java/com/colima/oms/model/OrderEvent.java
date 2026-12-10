package com.colima.oms.model;

import com.colima.oms.model.enums.OrderEventType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// Mirrors OrderEvent in contracts/oms-order-events.yaml
public record OrderEvent(
        int schemaVersion,
        UUID eventId,
        OrderEventType type,
        Instant occurredAt,
        String orderId,
        String countryCode,
        long storeId,
        long userId,
        BigDecimal total,
        String currency,
        String reason) {
}

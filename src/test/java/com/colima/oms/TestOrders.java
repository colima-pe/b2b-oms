package com.colima.oms;

import com.colima.oms.model.Order;
import com.colima.oms.model.OrderLine;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.service.OrderProperties;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// Sample data for the unit tests
public final class TestOrders {

    public static final Instant NOW = Instant.parse("2026-12-04T15:00:00Z");
    public static final String ID = "CRT.PE.00000001";
    public static final OrderProperties PROPERTIES =
            new OrderProperties(Duration.ofMinutes(15), Duration.ofSeconds(30), Duration.ofSeconds(10));

    private TestOrders() {
    }

    public static Order order(OrderStatus status) {
        return order(status, NOW.minusSeconds(60), NOW.plusSeconds(600));
    }

    public static Order order(OrderStatus status, Instant createdAt, Instant expiresAt) {
        return new Order(ID, UUID.randomUUID(), 1, 2, "PE", status, "PEN", new BigDecimal("295.00"),
                List.of(new OrderLine(1, "CEM-001", "Cemento", 10, new BigDecimal("29.50"), new BigDecimal("295.00"))),
                createdAt, expiresAt, null, null, null, null, null);
    }
}

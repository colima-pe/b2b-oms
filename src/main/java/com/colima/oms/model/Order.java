package com.colima.oms.model;

import com.colima.oms.model.enums.CancellationReason;
import com.colima.oms.model.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record Order(
        String orderId,
        UUID sourceId,
        long storeId,
        long siteId,
        String countryCode,
        OrderStatus status,
        String currency,
        BigDecimal total,
        List<OrderLine> lines,
        Instant createdAt,
        Instant expiresAt,
        Instant confirmedAt,
        Instant cancelledAt,
        CancellationReason cancellationReason,
        String rejectionReason,
        Confirmation confirmation) {
}

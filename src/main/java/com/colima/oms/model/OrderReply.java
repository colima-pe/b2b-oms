package com.colima.oms.model;

import com.colima.oms.model.enums.Result;

import java.util.UUID;

// Mirrors OrderReply in contracts/oms-order-commands.yaml
public record OrderReply(
        UUID sourceId,
        String type,
        String orderId,
        String confirmationId,
        Result result,
        String reason,
        Order order) {
}

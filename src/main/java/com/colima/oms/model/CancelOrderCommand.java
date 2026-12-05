package com.colima.oms.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.util.UUID;

// Mirrors CancelOrderCommand in contracts/oms-order-commands.yaml
public record CancelOrderCommand(
        @Min(1) @Max(1) int schemaVersion,
        @NotNull @Pattern(regexp = "CANCEL_ORDER") String type,
        @NotNull UUID sourceId,
        @NotNull @Pattern(regexp = "CRT\\.[A-Z]{2}\\.[0-9]{8}") String orderId,
        @NotNull Instant occurredAt,
        @NotNull @Pattern(regexp = "b2b-bff") String sender,
        @NotNull @Pattern(regexp = "PE|CO|AR|MX") String countryCode,
        @Positive long storeId,
        @Positive long siteId,
        @Positive long userId) {
}

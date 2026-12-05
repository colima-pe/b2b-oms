package com.colima.oms.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// Mirrors ConfirmOrderCommand in contracts/oms-order-commands.yaml
public record ConfirmOrderCommand(
        @Min(1) @Max(1) int schemaVersion,
        @NotNull @Pattern(regexp = "CONFIRM_ORDER") String type,
        @NotNull UUID sourceId,
        @NotNull @Pattern(regexp = "CRT\\.[A-Z]{2}\\.[0-9]{8}") String orderId,
        @NotNull Instant occurredAt,
        @NotNull @Pattern(regexp = "b2b-bff") String sender,
        @NotNull @Pattern(regexp = "PE|CO|AR|MX") String countryCode,
        @Positive long storeId,
        @Positive long siteId,
        @Positive long userId,
        @NotNull @Valid Payment payment) {

    public record Payment(@NotNull @DecimalMin("0") BigDecimal amount, @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {
    }
}

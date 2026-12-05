package com.colima.oms.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

// Mirrors CreateOrderCommand in contracts/oms-order-commands.yaml
public record CreateOrderCommand(
        @Min(1) @Max(1) int schemaVersion,
        @NotNull @Pattern(regexp = "CREATE_ORDER") String type,
        @NotNull UUID sourceId,
        @NotNull Instant occurredAt,
        @NotNull @Pattern(regexp = "b2b-bff") String sender,
        @NotNull @Pattern(regexp = "PE|CO|AR|MX") String countryCode,
        @Positive long storeId,
        @Positive long siteId,
        @Positive long userId,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Line> lines) {

    public record Line(@Positive long productId, @Positive int quantity) {
    }
}

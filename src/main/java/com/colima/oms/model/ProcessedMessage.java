package com.colima.oms.model;

import java.util.UUID;

public record ProcessedMessage(UUID sourceId, String type, long storeId, String orderId, Confirmation confirmation) {
}

package com.colima.oms.model;

import java.util.UUID;

// confirmation is the outcome of a confirm or a cancel; a cancel has no confirmationId
public record ProcessedMessage(UUID sourceId, String type, long storeId, String orderId, Confirmation confirmation) {
}

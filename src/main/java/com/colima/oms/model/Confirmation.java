package com.colima.oms.model;

import com.colima.oms.model.enums.Result;

public record Confirmation(String confirmationId, Result result, String reason) {
}

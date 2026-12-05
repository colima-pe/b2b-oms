package com.colima.oms.model;

import java.math.BigDecimal;
import java.util.List;

public record Reservation(String orderId, String status, List<Line> lines) {

    public record Line(long productId, String sku, String name, int quantity, BigDecimal unitPrice) {
    }
}

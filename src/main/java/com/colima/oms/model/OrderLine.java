package com.colima.oms.model;

import java.math.BigDecimal;

public record OrderLine(long productId, String sku, String name, int quantity, BigDecimal unitPrice, BigDecimal lineTotal) {
}

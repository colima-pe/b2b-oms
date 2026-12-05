package com.colima.oms.model;

import java.util.List;

public record OrderPage(List<Order> items, int page, int size, long totalItems, int totalPages) {

    public static OrderPage of(List<Order> items, int page, int size, long totalItems) {
        return new OrderPage(items, page, size, totalItems, (int) Math.ceilDiv(totalItems, (long) size));
    }
}

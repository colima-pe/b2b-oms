package com.colima.oms.controller;

import com.colima.oms.model.Order;
import com.colima.oms.model.OrderPage;
import com.colima.oms.service.OrderService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
class OrderController {

    private final OrderService orders;

    OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    OrderPage list(
            @RequestParam @Min(1) long storeId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return orders.list(storeId, page, size);
    }

    @GetMapping("/{orderId}")
    Order get(
            @PathVariable @Pattern(regexp = "CRT\\.[A-Z]{2}\\.[0-9]{8}") String orderId,
            @RequestParam @Min(1) long storeId) {
        return orders.get(orderId, storeId);
    }
}

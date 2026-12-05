package com.colima.oms.service;

import com.colima.oms.model.Order;
import com.colima.oms.model.enums.StockAction;
import com.colima.oms.repository.OrderRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Service
public class OrderMaintenanceService {

    private final OrderRepository orders;
    private final StockService stock;
    private final OrderProperties properties;
    private final Clock clock;

    public OrderMaintenanceService(OrderRepository orders, StockService stock, OrderProperties properties, Clock clock) {
        this.orders = orders;
        this.stock = stock;
        this.properties = properties;
        this.clock = clock;
    }

    // Cancels expired orders and finishes pending work with pim
    @Scheduled(fixedDelayString = "${oms.orders.maintenance-interval}",
            initialDelayString = "${oms.orders.maintenance-interval}")
    public void run() {
        Instant now = clock.instant();
        // Waits out the command ttl, so a confirmation sent in time is still processed first
        orders.cancelExpired(now.minus(properties.commandTtl()));
        for (String orderId : orders.findPendingBefore(now.minus(properties.reservationRetryAfter()))) {
            retryReservation(orders.find(orderId).orElseThrow(), now);
        }
        orders.findWithStockAction().forEach(stock::settle);
    }

    // A reservation that never succeeds is rejected and released, in case pim did take the stock
    private void retryReservation(Order order, Instant now) {
        if (order.createdAt().plus(properties.confirmationWindow()).isBefore(now)) {
            orders.markRejected(order.orderId(), "PIM_UNAVAILABLE", StockAction.RELEASE);
        } else {
            stock.reserve(order);
        }
    }
}

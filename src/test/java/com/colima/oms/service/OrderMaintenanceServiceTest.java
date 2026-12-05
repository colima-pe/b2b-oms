package com.colima.oms.service;

import com.colima.oms.TestOrders;
import com.colima.oms.model.Order;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.model.enums.StockAction;
import com.colima.oms.repository.OrderRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

class OrderMaintenanceServiceTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final StockService stock = mock(StockService.class);
    private final OrderMaintenanceService service = new OrderMaintenanceService(
            orders, stock, TestOrders.PROPERTIES, Clock.fixed(TestOrders.NOW, ZoneOffset.UTC));

    // A recent pending order gets another reservation attempt
    @Test
    void retriesRecentReservationsAndPendingWork() {
        Order recent = TestOrders.order(OrderStatus.PENDING);
        pending(recent);
        given(orders.findWithStockAction()).willReturn(List.of("CRT.PE.00000002"));

        service.run();

        then(orders).should().cancelExpired(TestOrders.NOW.minusSeconds(30));
        then(stock).should().reserve(recent);
        then(stock).should().settle("CRT.PE.00000002");
    }

    // After the confirmation window the order is given up
    @Test
    void rejectsReservationsThatNeverSucceeded() {
        pending(TestOrders.order(OrderStatus.PENDING, TestOrders.NOW.minusSeconds(901), null));

        service.run();

        then(orders).should().markRejected(TestOrders.ID, "PIM_UNAVAILABLE", StockAction.RELEASE);
        then(stock).should(org.mockito.Mockito.never()).reserve(any());
    }

    private void pending(Order order) {
        given(orders.findPendingBefore(any())).willReturn(List.of(order.orderId()));
        given(orders.find(order.orderId())).willReturn(Optional.of(order));
    }
}

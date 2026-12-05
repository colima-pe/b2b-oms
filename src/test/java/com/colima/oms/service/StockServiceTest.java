package com.colima.oms.service;

import com.colima.oms.TestOrders;
import com.colima.oms.client.PimClient;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.model.enums.StockAction;
import com.colima.oms.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

class StockServiceTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final PimClient pim = mock(PimClient.class);
    private final StockService service = new StockService(orders, pim, TransactionOperations.withoutTransaction(),
            TestOrders.PROPERTIES, Clock.fixed(TestOrders.NOW, ZoneOffset.UTC));

    // An unreachable pim leaves the order waiting for a retry
    @Test
    void keepsTheOrderPendingWhenPimFails() {
        given(pim.reserve(any(), any())).willThrow(new RestClientException("down"));

        service.reserve(TestOrders.order(OrderStatus.PENDING));

        then(orders).shouldHaveNoInteractions();
    }

    // The pending action is cleared once pim accepts it
    @ParameterizedTest
    @EnumSource(StockAction.class)
    void settlesThePendingAction(StockAction action) {
        given(orders.findStockAction(TestOrders.ID)).willReturn(Optional.of(action));

        service.settle(TestOrders.ID);

        if (action == StockAction.COMMIT) {
            then(pim).should().commit(TestOrders.ID);
        } else {
            then(pim).should().release(TestOrders.ID);
        }
        then(orders).should().clearStockAction(TestOrders.ID);
    }

    // A failed release is kept to be retried
    @Test
    void keepsTheActionWhenPimFails() {
        given(orders.findStockAction(TestOrders.ID)).willReturn(Optional.of(StockAction.RELEASE));
        willThrow(new RestClientException("down")).given(pim).release(TestOrders.ID);

        service.settle(TestOrders.ID);

        then(orders).should(org.mockito.Mockito.never()).clearStockAction(any());
        then(orders).should().markStockAttempt(TestOrders.ID, TestOrders.NOW);
    }
}

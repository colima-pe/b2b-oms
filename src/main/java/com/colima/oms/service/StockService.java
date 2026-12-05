package com.colima.oms.service;

import com.colima.oms.client.PimClient;
import com.colima.oms.model.Order;
import com.colima.oms.model.Reservation;
import com.colima.oms.model.ReservationRequest;
import com.colima.oms.model.enums.StockAction;
import com.colima.oms.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;

// Talks to pim outside database transactions
@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final OrderRepository orders;
    private final PimClient pim;
    private final TransactionOperations transaction;
    private final OrderProperties properties;
    private final Clock clock;

    public StockService(OrderRepository orders, PimClient pim, TransactionOperations transaction,
                        OrderProperties properties, Clock clock) {
        this.orders = orders;
        this.pim = pim;
        this.transaction = transaction;
        this.properties = properties;
        this.clock = clock;
    }

    // A pim failure leaves the order PENDING for the retry task
    public void reserve(Order order) {
        ReservationRequest request = new ReservationRequest(order.siteId(), order.lines().stream()
                .map(line -> new ReservationRequest.Line(line.productId(), line.quantity()))
                .toList());
        try {
            Reservation reservation = pim.reserve(order.orderId(), request);
            BigDecimal total = reservation.lines().stream()
                    .map(line -> line.unitPrice().multiply(BigDecimal.valueOf(line.quantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            transaction.executeWithoutResult(status -> orders.markCreated(order.orderId(), total,
                    clock.instant().plus(properties.confirmationWindow()), reservation.lines()));
        } catch (HttpClientErrorException.Conflict e) {
            Map<?, ?> problem = e.getResponseBodyAs(Map.class);
            String reason = problem == null ? "PRODUCT_UNAVAILABLE" : String.valueOf(problem.get("reason"));
            orders.markRejected(order.orderId(), reason, null);
        } catch (RestClientException e) {
            log.warn("Reservation of {} will be retried", order.orderId(), e);
        }
    }

    // Commits or releases the stock; the pending action survives failures
    public void settle(String orderId) {
        orders.findStockAction(orderId).ifPresent(action -> {
            try {
                if (action == StockAction.COMMIT) {
                    pim.commit(orderId);
                } else {
                    pim.release(orderId);
                }
                orders.clearStockAction(orderId);
            } catch (RestClientException e) {
                log.warn("{} of {} will be retried", action, orderId, e);
                orders.markStockAttempt(orderId, clock.instant());
            }
        });
    }
}

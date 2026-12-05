package com.colima.oms.repository;

import com.colima.oms.TestAuth;
import com.colima.oms.TestEnvironment;
import com.colima.oms.TestcontainersConfiguration;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.model.Reservation;
import com.colima.oms.model.enums.CancellationReason;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.model.enums.StockAction;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("component")
@Import({TestcontainersConfiguration.class, TestEnvironment.class, TestAuth.class})
@SpringBootTest
@Transactional
class OrderRepositoryTest {

    @Autowired
    OrderRepository orders;

    @Test
    void numbersIdsPerPrefixAndCountry() {
        assertThat(orders.nextId("CRT", "CO")).isEqualTo("CRT.CO.00000001");
        assertThat(orders.nextId("CRT", "CO")).isEqualTo("CRT.CO.00000002");
        assertThat(orders.nextId("CRT", "AR")).isEqualTo("CRT.AR.00000001");
        assertThat(orders.nextId("CNF", "CO")).isEqualTo("CNF.CO.00000001");
    }

    @Test
    void cancelsOnlyExpiredOrdersAndOwesTheRelease() {
        Instant now = Instant.now();
        String expired = created(now.minusSeconds(1));
        String alive = created(now.plusSeconds(600));

        orders.cancelExpired(now);

        assertThat(orders.find(expired).orElseThrow().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(orders.find(alive).orElseThrow().status()).isEqualTo(OrderStatus.CREATED);
        assertThat(orders.findStockAction(expired)).contains(StockAction.RELEASE);
        assertThat(orders.findWithStockAction()).contains(expired).doesNotContain(alive);
        orders.clearStockAction(expired);
        assertThat(orders.findStockAction(expired)).isEmpty();
    }

    @Test
    void keepsWhyAnOrderWasCancelled() {
        Instant now = Instant.now();
        String requested = created(now.plusSeconds(600));
        String expired = created(now.minusSeconds(1));

        orders.markCancelled(requested, now, CancellationReason.REQUESTED);
        orders.cancelExpired(now);

        assertThat(orders.find(requested).orElseThrow().cancellationReason()).isEqualTo(CancellationReason.REQUESTED);
        assertThat(orders.find(expired).orElseThrow().cancellationReason()).isEqualTo(CancellationReason.EXPIRED);
        assertThat(orders.findStockAction(requested)).contains(StockAction.RELEASE);
    }

    @Test
    void putsRecentlyFailedStockActionsLast() {
        Instant now = Instant.now();
        String failed = created(now.minusSeconds(1));
        String waiting = created(now.minusSeconds(1));
        orders.cancelExpired(now);

        orders.markStockAttempt(failed, now);

        assertThat(orders.findWithStockAction()).containsSubsequence(waiting, failed);
    }

    private String created(Instant expiresAt) {
        String orderId = orders.nextId("CRT", "PE");
        orders.insertOrder(orderId, new CreateOrderCommand(1, "CREATE_ORDER", UUID.randomUUID(), Instant.now(),
                "b2b-bff", "PE", 1, 2, 1, List.of(new CreateOrderCommand.Line(1, 10))), "PEN", Instant.now());
        assertThat(orders.findPendingBefore(Instant.now().plusSeconds(5))).contains(orderId);
        orders.markCreated(orderId, BigDecimal.TEN, expiresAt,
                List.of(new Reservation.Line(1, "CEM-001", "Cemento", 10, BigDecimal.ONE)));
        return orderId;
    }
}

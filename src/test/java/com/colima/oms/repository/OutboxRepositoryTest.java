package com.colima.oms.repository;

import com.colima.oms.TestAuth;
import com.colima.oms.TestEnvironment;
import com.colima.oms.TestcontainersConfiguration;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.model.OrderEvent;
import com.colima.oms.model.PendingEvent;
import com.colima.oms.model.Reservation;
import com.colima.oms.model.enums.CancellationReason;
import com.colima.oms.model.enums.OrderEventType;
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
import static org.assertj.core.api.Assertions.tuple;

@Tag("component")
@Import({TestcontainersConfiguration.class, TestEnvironment.class, TestAuth.class})
@SpringBootTest
@Transactional
class OutboxRepositoryTest {

    @Autowired
    OrderRepository orders;

    @Autowired
    OutboxRepository outbox;

    @Test
    void savesOneEventForEachRealChange() {
        Instant now = Instant.now();
        String cancelled = pending();
        String rejected = pending();

        orders.markCreated(cancelled, new BigDecimal("295.00"), now.plusSeconds(600),
                List.of(new Reservation.Line(1, "SKU", "Cement", 10, new BigDecimal("29.50"))));
        orders.markCancelled(cancelled, now, CancellationReason.REQUESTED);
        orders.markCancelled(cancelled, now, CancellationReason.REQUESTED);
        orders.markRejected(rejected, "INSUFFICIENT_STOCK", null);
        orders.markRejected(rejected, "INSUFFICIENT_STOCK", null);

        assertThat(eventsOf(cancelled)).extracting(OrderEvent::type, OrderEvent::reason).containsExactly(
                tuple(OrderEventType.ORDER_CREATED, null), tuple(OrderEventType.ORDER_CANCELLED, "REQUESTED"));
        assertThat(eventsOf(rejected)).extracting(OrderEvent::type, OrderEvent::reason, OrderEvent::total)
                .containsExactly(tuple(OrderEventType.ORDER_REJECTED, "INSUFFICIENT_STOCK", null));
    }

    @Test
    void forgetsPublishedEvents() {
        String orderId = pending();
        orders.markRejected(orderId, "PIM_UNAVAILABLE", null);

        outbox.findPending(100).forEach(event -> outbox.markPublished(event.id(), Instant.now()));

        assertThat(eventsOf(orderId)).isEmpty();
    }

    private List<OrderEvent> eventsOf(String orderId) {
        return outbox.findPending(100).stream()
                .map(PendingEvent::event)
                .filter(event -> event.orderId().equals(orderId))
                .toList();
    }

    private String pending() {
        String orderId = orders.nextId("CRT", "MX");
        orders.insertOrder(orderId, new CreateOrderCommand(1, "CREATE_ORDER", UUID.randomUUID(), Instant.now(),
                "b2b-bff", "MX", 5, 2, 1, List.of(new CreateOrderCommand.Line(1, 10))), "MXN", Instant.now());
        return orderId;
    }
}

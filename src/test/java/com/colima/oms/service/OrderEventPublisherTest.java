package com.colima.oms.service;

import com.colima.oms.TestOrders;
import com.colima.oms.exception.EventPublishingException;
import com.colima.oms.model.OrderEvent;
import com.colima.oms.model.PendingEvent;
import com.colima.oms.model.enums.OrderEventType;
import com.colima.oms.producer.OrderEventProducer;
import com.colima.oms.repository.OutboxRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

class OrderEventPublisherTest {

    private final OutboxRepository outbox = mock(OutboxRepository.class);
    private final OrderEventProducer producer = mock(OrderEventProducer.class);
    private final OrderEventPublisher publisher =
            new OrderEventPublisher(outbox, producer, Clock.fixed(TestOrders.NOW, ZoneOffset.UTC));

    // Each event is marked only after Kafka accepted it
    @Test
    void publishesPendingEvents() {
        given(outbox.findPending(100)).willReturn(List.of(pending(1)));

        publisher.publishPending();

        then(producer).should().send(pending(1).event());
        then(outbox).should().markPublished(1, TestOrders.NOW);
    }

    // A failure keeps that event and the ones behind it for the next run
    @Test
    void stopsAtTheFirstFailure() {
        given(outbox.findPending(100)).willReturn(List.of(pending(1), pending(2)));
        willThrow(new EventPublishingException(new IllegalStateException("down"))).given(producer).send(any());

        publisher.publishPending();

        then(producer).should().send(any());
        then(outbox).should(never()).markPublished(anyLong(), any());
    }

    private static PendingEvent pending(long id) {
        return new PendingEvent(id, new OrderEvent(1, new UUID(0, id), OrderEventType.ORDER_CREATED, TestOrders.NOW,
                TestOrders.ID, "PE", 1, 1, null, "PEN", null));
    }
}

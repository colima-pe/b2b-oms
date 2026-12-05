package com.colima.oms.service;

import com.colima.oms.exception.EventPublishingException;
import com.colima.oms.model.PendingEvent;
import com.colima.oms.producer.OrderEventProducer;
import com.colima.oms.repository.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;

@Service
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);
    private static final int BATCH = 100;

    private final OutboxRepository outbox;
    private final OrderEventProducer producer;
    private final Clock clock;

    public OrderEventPublisher(OutboxRepository outbox, OrderEventProducer producer, Clock clock) {
        this.outbox = outbox;
        this.producer = producer;
        this.clock = clock;
    }

    // Stops at the first failure to keep the order; a crash after sending only repeats an event
    @Scheduled(fixedDelayString = "${oms.events.publish-interval}")
    public void publishPending() {
        for (PendingEvent pending : outbox.findPending(BATCH)) {
            try {
                producer.send(pending.event());
            } catch (EventPublishingException e) {
                log.warn("Event of {} will be retried", pending.event().orderId(), e);
                return;
            }
            outbox.markPublished(pending.id(), clock.instant());
        }
    }
}

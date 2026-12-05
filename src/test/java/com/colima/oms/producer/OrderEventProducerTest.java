package com.colima.oms.producer;

import com.colima.oms.TestOrders;
import com.colima.oms.exception.EventPublishingException;
import com.colima.oms.model.OrderEvent;
import com.colima.oms.model.enums.OrderEventType;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class OrderEventProducerTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<Object, Object> kafka = mock(KafkaTemplate.class);
    private final OrderEventProducer producer =
            new OrderEventProducer(kafka, JsonMapper.builder().build(), "oms.order-events");
    private final OrderEvent event = new OrderEvent(1, UUID.randomUUID(), OrderEventType.ORDER_CREATED,
            TestOrders.NOW, TestOrders.ID, "PE", 1, 1, null, "PEN", null);

    // Both an immediate and a delayed failure are reported the same way
    @Test
    void reportsEventsThatKafkaDidNotAccept() {
        given(kafka.send(eq("oms.order-events"), eq(TestOrders.ID), any()))
                .willThrow(new KafkaException("no metadata"))
                .willReturn(CompletableFuture.failedFuture(new IllegalStateException("down")));

        assertThatThrownBy(() -> producer.send(event)).isInstanceOf(EventPublishingException.class);
        assertThatThrownBy(() -> producer.send(event)).isInstanceOf(EventPublishingException.class);
    }
}

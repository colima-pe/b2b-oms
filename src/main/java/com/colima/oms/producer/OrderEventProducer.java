package com.colima.oms.producer;

import com.colima.oms.exception.EventPublishingException;
import com.colima.oms.model.OrderEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class OrderEventProducer {

    private final KafkaTemplate<Object, Object> kafka;
    private final JsonMapper json;
    private final String topic;

    public OrderEventProducer(KafkaTemplate<Object, Object> kafka, JsonMapper json,
                              @Value("${oms.topics.order-events}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    // Returns only once Kafka has the event
    public void send(OrderEvent event) {
        try {
            kafka.send(topic, event.orderId(), json.writeValueAsString(event)).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EventPublishingException(e);
        } catch (ExecutionException | TimeoutException | KafkaException e) {
            throw new EventPublishingException(e);
        }
    }
}

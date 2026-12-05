package com.colima.oms.consumer;

import com.colima.oms.exception.InvalidCommandException;
import com.colima.oms.model.CancelOrderCommand;
import com.colima.oms.model.ConfirmOrderCommand;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.model.OrderReply;
import com.colima.oms.service.OrderService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.Set;

@Component
class OrderCommandConsumer {

    private final OrderService orders;
    private final JsonMapper json;
    private final Validator validator;

    OrderCommandConsumer(OrderService orders, JsonMapper json, Validator validator) {
        this.orders = orders;
        this.json = json;
        this.validator = validator;
    }

    // The reply goes to the topic named in the request headers; null sends nothing
    @KafkaListener(topics = "${oms.topics.order-commands}")
    @SendTo
    String receive(String payload) {
        return handle(payload).map(json::writeValueAsString).orElse(null);
    }

    private Optional<OrderReply> handle(String payload) {
        try {
            String type = json.readTree(payload).path("type").asString("");
            return switch (type) {
                case "CREATE_ORDER" -> orders.create(valid(json.readValue(payload, CreateOrderCommand.class)));
                case "CONFIRM_ORDER" -> orders.confirm(valid(json.readValue(payload, ConfirmOrderCommand.class)));
                case "CANCEL_ORDER" -> orders.cancel(valid(json.readValue(payload, CancelOrderCommand.class)));
                default -> throw new InvalidCommandException("Unknown command type: " + type);
            };
        } catch (JacksonException e) {
            throw new InvalidCommandException("Unreadable command", e);
        }
    }

    // Kafka messages skip controller validation
    private <T> T valid(T command) {
        Set<ConstraintViolation<T>> violations = validator.validate(command);
        if (!violations.isEmpty()) {
            throw new InvalidCommandException("Invalid command: " + violations.stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .sorted()
                    .toList());
        }
        return command;
    }
}

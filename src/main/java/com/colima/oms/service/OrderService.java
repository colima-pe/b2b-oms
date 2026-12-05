package com.colima.oms.service;

import com.colima.oms.exception.OrderNotFoundException;
import com.colima.oms.model.CancelOrderCommand;
import com.colima.oms.model.ConfirmOrderCommand;
import com.colima.oms.model.Confirmation;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.model.Order;
import com.colima.oms.model.OrderPage;
import com.colima.oms.model.OrderReply;
import com.colima.oms.model.ProcessedMessage;
import com.colima.oms.model.enums.CancellationReason;
import com.colima.oms.model.enums.Country;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.model.enums.Result;
import com.colima.oms.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;

@Service
public class OrderService {

    private static final String CREATE = "CREATE_ORDER";
    private static final String CONFIRM = "CONFIRM_ORDER";
    private static final String CANCEL = "CANCEL_ORDER";

    private final OrderRepository orders;
    private final StockService stock;
    private final TransactionOperations transaction;
    private final OrderProperties properties;
    private final Clock clock;

    public OrderService(OrderRepository orders, StockService stock, TransactionOperations transaction,
                        OrderProperties properties, Clock clock) {
        this.orders = orders;
        this.stock = stock;
        this.transaction = transaction;
        this.properties = properties;
        this.clock = clock;
    }

    // Empty when the command is too old: the bff already gave up waiting
    public Optional<OrderReply> create(CreateOrderCommand command) {
        Optional<ProcessedMessage> previous = orders.findProcessed(command.sourceId());
        if (previous.isPresent()) {
            return Optional.of(replay(previous.get(), CREATE, command.storeId()));
        }
        if (isStale(command.occurredAt())) {
            return Optional.empty();
        }
        if (hasRepeatedProducts(command)) {
            return Optional.of(rejected(command.sourceId(), CREATE, null, "REPEATED_PRODUCT", null));
        }
        Country country = Country.valueOf(command.countryCode());
        String orderId = transaction.execute(status -> {
            String id = orders.nextId("CRT", country.name());
            orders.insertOrder(id, command, country.currency(), clock.instant());
            orders.insertProcessed(new ProcessedMessage(command.sourceId(), CREATE, command.storeId(), id, null));
            return id;
        });
        stock.reserve(orders.find(orderId).orElseThrow());
        stock.settle(orderId);
        Order order = orders.find(orderId).orElseThrow();
        Result result = order.status() == OrderStatus.REJECTED ? Result.REJECTED : Result.ACCEPTED;
        return Optional.of(new OrderReply(command.sourceId(), CREATE, orderId, null, result,
                order.rejectionReason(), order));
    }

    public Optional<OrderReply> confirm(ConfirmOrderCommand command) {
        Optional<ProcessedMessage> previous = orders.findProcessed(command.sourceId());
        if (previous.isPresent()) {
            return Optional.of(replay(previous.get(), CONFIRM, command.storeId()));
        }
        if (isStale(command.occurredAt())) {
            return Optional.empty();
        }
        Optional<Confirmation> confirmation = transaction.execute(status -> decide(command));
        if (confirmation.isEmpty()) {
            return Optional.of(rejected(command.sourceId(), CONFIRM, command.orderId(), "ORDER_NOT_FOUND", null));
        }
        stock.settle(command.orderId());
        Confirmation decided = confirmation.get();
        return Optional.of(new OrderReply(command.sourceId(), CONFIRM, command.orderId(), decided.confirmationId(),
                decided.result(), decided.reason(), orders.find(command.orderId()).orElseThrow()));
    }

    public Optional<OrderReply> cancel(CancelOrderCommand command) {
        Optional<ProcessedMessage> previous = orders.findProcessed(command.sourceId());
        if (previous.isPresent()) {
            return Optional.of(replay(previous.get(), CANCEL, command.storeId()));
        }
        if (isStale(command.occurredAt())) {
            return Optional.empty();
        }
        Optional<Confirmation> outcome = transaction.execute(status -> annul(command));
        if (outcome.isEmpty()) {
            return Optional.of(rejected(command.sourceId(), CANCEL, command.orderId(), "ORDER_NOT_FOUND", null));
        }
        stock.settle(command.orderId());
        return Optional.of(new OrderReply(command.sourceId(), CANCEL, command.orderId(), null,
                outcome.get().result(), outcome.get().reason(), orders.find(command.orderId()).orElseThrow()));
    }

    public Order get(String orderId, long storeId) {
        return orders.find(orderId)
                .filter(order -> order.storeId() == storeId)
                .orElseThrow(OrderNotFoundException::new);
    }

    public OrderPage list(long storeId, int page, int size) {
        return OrderPage.of(orders.findByStore(storeId, size, (long) page * size), page, size,
                orders.countByStore(storeId));
    }

    // Only a CREATED order holds stock to give back; cancelling twice is not an error
    private Optional<Confirmation> annul(CancelOrderCommand command) {
        Optional<Order> found = orders.lock(command.orderId())
                .filter(order -> order.storeId() == command.storeId());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Order order = found.get();
        if (order.status() == OrderStatus.CREATED) {
            CancellationReason cause = command.occurredAt().isBefore(order.expiresAt())
                    ? CancellationReason.REQUESTED : CancellationReason.EXPIRED;
            orders.markCancelled(order.orderId(), clock.instant(), cause);
        }
        boolean allowed = order.status() == OrderStatus.CREATED || order.status() == OrderStatus.CANCELLED;
        Confirmation outcome = new Confirmation(null,
                allowed ? Result.ACCEPTED : Result.REJECTED, allowed ? null : "INVALID_STATE");
        orders.insertProcessed(new ProcessedMessage(
                command.sourceId(), CANCEL, command.storeId(), order.orderId(), outcome));
        return Optional.of(outcome);
    }

    private Optional<Confirmation> decide(ConfirmOrderCommand command) {
        Optional<Order> found = orders.lock(command.orderId())
                .filter(order -> order.storeId() == command.storeId());
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Order order = found.get();
        String reason = rejectionReason(order, command);
        Confirmation confirmation = new Confirmation(orders.nextId("CNF", order.countryCode()),
                reason == null ? Result.ACCEPTED : Result.REJECTED, reason);
        if (reason == null) {
            orders.markConfirmed(order.orderId(), clock.instant());
        } else if ("ORDER_EXPIRED".equals(reason)) {
            orders.markCancelled(order.orderId(), clock.instant(), CancellationReason.EXPIRED);
        }
        // A confirmed order keeps the confirmation that closed it
        if (order.status() != OrderStatus.CONFIRMED) {
            orders.saveConfirmation(order.orderId(), confirmation);
        }
        orders.insertProcessed(new ProcessedMessage(
                command.sourceId(), CONFIRM, command.storeId(), order.orderId(), confirmation));
        return Optional.of(confirmation);
    }

    private static String rejectionReason(Order order, ConfirmOrderCommand command) {
        if (order.status() == OrderStatus.CANCELLED) {
            return order.cancellationReason() == CancellationReason.REQUESTED ? "INVALID_STATE" : "ORDER_EXPIRED";
        }
        if (order.status() != OrderStatus.CREATED) {
            return "INVALID_STATE";
        }
        if (!command.occurredAt().isBefore(order.expiresAt())) {
            return "ORDER_EXPIRED";
        }
        boolean paid = command.payment().amount().compareTo(order.total()) == 0
                && command.payment().currency().equals(order.currency());
        return paid ? null : "AMOUNT_MISMATCH";
    }

    // A repeated sourceId answers with the original outcome and the current order
    private OrderReply replay(ProcessedMessage previous, String type, long storeId) {
        if (!previous.type().equals(type) || previous.storeId() != storeId) {
            return rejected(previous.sourceId(), type, null, "INVALID_STATE", null);
        }
        Order order = orders.find(previous.orderId()).orElseThrow();
        Confirmation confirmation = previous.confirmation();
        if (confirmation != null) {
            return new OrderReply(previous.sourceId(), type, order.orderId(), confirmation.confirmationId(),
                    confirmation.result(), confirmation.reason(), order);
        }
        Result result = order.status() == OrderStatus.REJECTED ? Result.REJECTED : Result.ACCEPTED;
        return new OrderReply(previous.sourceId(), type, order.orderId(), null, result, order.rejectionReason(), order);
    }

    private static OrderReply rejected(UUID sourceId, String type, String orderId, String reason, Order order) {
        return new OrderReply(sourceId, type, orderId, null, Result.REJECTED, reason, order);
    }

    private boolean isStale(Instant occurredAt) {
        return occurredAt.plus(properties.commandTtl()).isBefore(clock.instant());
    }

    private static boolean hasRepeatedProducts(CreateOrderCommand command) {
        HashSet<Long> products = new HashSet<>();
        return !command.lines().stream().allMatch(line -> products.add(line.productId()));
    }
}

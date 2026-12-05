package com.colima.oms.service;

import com.colima.oms.TestOrders;
import com.colima.oms.exception.OrderNotFoundException;
import com.colima.oms.model.CancelOrderCommand;
import com.colima.oms.model.ConfirmOrderCommand;
import com.colima.oms.model.Confirmation;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.model.OrderReply;
import com.colima.oms.model.ProcessedMessage;
import com.colima.oms.model.enums.CancellationReason;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.model.enums.Result;
import com.colima.oms.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

class OrderServiceTest {

    private static final UUID SOURCE = UUID.randomUUID();

    private final OrderRepository orders = mock(OrderRepository.class);
    private final StockService stock = mock(StockService.class);
    private final OrderService service = new OrderService(orders, stock, TransactionOperations.withoutTransaction(),
            TestOrders.PROPERTIES, Clock.fixed(TestOrders.NOW, ZoneOffset.UTC));

    // The order id is made here, using the country of the command
    @Test
    void createsAnOrderWithItsCountryId() {
        given(orders.nextId("CRT", "PE")).willReturn(TestOrders.ID);
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(OrderStatus.CREATED)));

        OrderReply reply = service.create(create(TestOrders.NOW, 1)).orElseThrow();

        assertThat(reply.orderId()).isEqualTo(TestOrders.ID);
        assertThat(reply.result()).isEqualTo(Result.ACCEPTED);
        then(orders).should().insertOrder(TestOrders.ID, create(TestOrders.NOW, 1), "PEN", TestOrders.NOW);
        then(stock).should().reserve(any());
    }

    // The bff stopped waiting, so nothing is created
    @Test
    void ignoresStaleCommands() {
        Instant old = TestOrders.NOW.minusSeconds(31);

        assertThat(service.create(create(old, 1))).isEmpty();
        assertThat(service.confirm(confirm(old, "295.00"))).isEmpty();

        then(orders).should(never()).insertOrder(any(), any(), any(), any());
    }

    // Each product appears once per order
    @Test
    void rejectsRepeatedProducts() {
        OrderReply reply = service.create(create(TestOrders.NOW, 2)).orElseThrow();

        assertThat(reply.reason()).isEqualTo("REPEATED_PRODUCT");
        then(stock).shouldHaveNoInteractions();
    }

    // A repeated operation returns the original outcome
    @Test
    void replaysAProcessedOperation() {
        given(orders.findProcessed(SOURCE)).willReturn(Optional.of(new ProcessedMessage(SOURCE, "CONFIRM_ORDER", 1,
                TestOrders.ID, new Confirmation("CNF.PE.00000001", Result.ACCEPTED, null))));
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(OrderStatus.CONFIRMED)));

        OrderReply reply = service.confirm(confirm(TestOrders.NOW, "295.00")).orElseThrow();

        assertThat(reply.confirmationId()).isEqualTo("CNF.PE.00000001");
        then(orders).should(never()).markConfirmed(any(), any());
    }

    // Only a live order paid with the exact total is confirmed
    @ParameterizedTest
    @CsvSource(value = {
            "CREATED, 295.00, null",
            "CREATED, 1.00, AMOUNT_MISMATCH",
            "CANCELLED, 295.00, ORDER_EXPIRED",
            "CONFIRMED, 295.00, INVALID_STATE"}, nullValues = "null")
    void decidesTheConfirmation(OrderStatus status, String amount, String reason) {
        given(orders.lock(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(status)));
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(status)));
        given(orders.nextId("CNF", "PE")).willReturn("CNF.PE.00000001");

        OrderReply reply = service.confirm(confirm(TestOrders.NOW, amount)).orElseThrow();

        assertThat(reply.reason()).isEqualTo(reason);
        then(orders).should(reason == null ? times(1) : never()).markConfirmed(TestOrders.ID, TestOrders.NOW);
    }

    // A late payment cancels the order even before the task runs
    @Test
    void cancelsAnOrderPaidTooLate() {
        var expired = TestOrders.order(OrderStatus.CREATED, TestOrders.NOW.minusSeconds(1000), TestOrders.NOW);
        given(orders.lock(TestOrders.ID)).willReturn(Optional.of(expired));
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(expired));
        given(orders.nextId("CNF", "PE")).willReturn("CNF.PE.00000001");

        OrderReply reply = service.confirm(confirm(TestOrders.NOW, "295.00")).orElseThrow();

        assertThat(reply.reason()).isEqualTo("ORDER_EXPIRED");
        then(orders).should().markCancelled(TestOrders.ID, TestOrders.NOW, CancellationReason.EXPIRED);
    }

    // Only a CREATED order is cancelled, and repeating it on a CANCELLED one is fine
    @ParameterizedTest
    @CsvSource(value = {
            "CREATED, ACCEPTED, null, 1",
            "CANCELLED, ACCEPTED, null, 0",
            "PENDING, REJECTED, INVALID_STATE, 0",
            "CONFIRMED, REJECTED, INVALID_STATE, 0"}, nullValues = "null")
    void decidesTheCancellation(OrderStatus status, Result result, String reason, int changes) {
        given(orders.lock(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(status)));
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(status)));

        OrderReply reply = service.cancel(cancel(TestOrders.NOW, 1)).orElseThrow();

        assertThat(reply.result()).isEqualTo(result);
        assertThat(reply.reason()).isEqualTo(reason);
        assertThat(reply.confirmationId()).isNull();
        then(orders).should(times(changes)).markCancelled(TestOrders.ID, TestOrders.NOW, CancellationReason.REQUESTED);
    }

    // A cancel that arrives after the deadline counts as expiry
    @Test
    void recordsExpiryWhenCancelledTooLate() {
        var expired = TestOrders.order(OrderStatus.CREATED, TestOrders.NOW.minusSeconds(1000), TestOrders.NOW);
        given(orders.lock(TestOrders.ID)).willReturn(Optional.of(expired));
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(expired));

        service.cancel(cancel(TestOrders.NOW, 1));

        then(orders).should().markCancelled(TestOrders.ID, TestOrders.NOW, CancellationReason.EXPIRED);
    }

    // Stale and foreign cancellations change nothing
    @Test
    void ignoresStaleOrForeignCancellations() {
        given(orders.lock(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(OrderStatus.CREATED)));

        Optional<OrderReply> stale = service.cancel(cancel(TestOrders.NOW.minusSeconds(31), 1));
        OrderReply foreign = service.cancel(cancel(TestOrders.NOW, 99)).orElseThrow();

        assertThat(stale).isEmpty();
        assertThat(foreign.reason()).isEqualTo("ORDER_NOT_FOUND");
        then(orders).should(never()).markCancelled(any(), any(), any());
        then(stock).shouldHaveNoInteractions();
    }

    // Another store cannot confirm nor read the order
    @Test
    void hidesOrdersOfOtherStores() {
        assertThat(service.confirm(confirm(TestOrders.NOW, "295.00")).orElseThrow().reason())
                .isEqualTo("ORDER_NOT_FOUND");
        given(orders.find(TestOrders.ID)).willReturn(Optional.of(TestOrders.order(OrderStatus.CREATED)));

        assertThatThrownBy(() -> service.get(TestOrders.ID, 99)).isInstanceOf(OrderNotFoundException.class);
        assertThat(service.get(TestOrders.ID, 1).orderId()).isEqualTo(TestOrders.ID);
    }

    private static CreateOrderCommand create(Instant occurredAt, int copies) {
        return new CreateOrderCommand(1, "CREATE_ORDER", SOURCE, occurredAt, "b2b-bff", "PE", 1, 2, 1,
                java.util.Collections.nCopies(copies, new CreateOrderCommand.Line(1, 10)));
    }

    private static CancelOrderCommand cancel(Instant occurredAt, long storeId) {
        return new CancelOrderCommand(1, "CANCEL_ORDER", SOURCE, TestOrders.ID, occurredAt, "b2b-bff", "PE", storeId, 2, 1);
    }

    private static ConfirmOrderCommand confirm(Instant occurredAt, String amount) {
        return new ConfirmOrderCommand(1, "CONFIRM_ORDER", SOURCE, TestOrders.ID, occurredAt, "b2b-bff", "PE", 1, 2, 1,
                new ConfirmOrderCommand.Payment(new BigDecimal(amount), "PEN"));
    }
}

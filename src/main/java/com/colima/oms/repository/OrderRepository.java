package com.colima.oms.repository;

import com.colima.oms.model.Confirmation;
import com.colima.oms.model.CreateOrderCommand;
import com.colima.oms.model.Order;
import com.colima.oms.model.OrderLine;
import com.colima.oms.model.ProcessedMessage;
import com.colima.oms.model.Reservation;
import com.colima.oms.model.enums.CancellationReason;
import com.colima.oms.model.enums.OrderEventType;
import com.colima.oms.model.enums.OrderStatus;
import com.colima.oms.model.enums.Result;
import com.colima.oms.model.enums.StockAction;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class OrderRepository {

    private static final String SELECT_ORDER = """
            SELECT order_id, source_id, store_id, site_id, country_code, status, currency, total, created_at,
                   expires_at, confirmed_at, cancelled_at, cancellation_reason, rejection_reason,
                   confirmation_id, confirmation_result, confirmation_reason
            FROM customer_order
            """;

    private final JdbcClient jdbc;

    public OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // Consecutive per prefix and country, such as CRT.PE.00000001
    public String nextId(String prefix, String countryCode) {
        long number = jdbc.sql("""
                        INSERT INTO id_sequence (prefix, country_code, last_value) VALUES (?, ?, 1)
                        ON CONFLICT (prefix, country_code) DO UPDATE SET last_value = id_sequence.last_value + 1
                        RETURNING last_value
                        """)
                .params(prefix, countryCode)
                .query(Long.class)
                .single();
        return "%s.%s.%08d".formatted(prefix, countryCode, number);
    }

    public void insertOrder(String orderId, CreateOrderCommand command, String currency, Instant now) {
        jdbc.sql("""
                        INSERT INTO customer_order
                            (order_id, source_id, store_id, site_id, user_id, country_code, status, currency, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)
                        """)
                .params(orderId, command.sourceId(), command.storeId(), command.siteId(), command.userId(),
                        command.countryCode(), currency, Timestamp.from(now))
                .update();
        for (CreateOrderCommand.Line line : command.lines()) {
            jdbc.sql("INSERT INTO order_line (order_id, product_id, quantity) VALUES (?, ?, ?)")
                    .params(orderId, line.productId(), line.quantity())
                    .update();
        }
    }

    public void insertProcessed(ProcessedMessage message) {
        Confirmation confirmation = message.confirmation();
        jdbc.sql("""
                        INSERT INTO processed_message (source_id, type, store_id, order_id, confirmation_id, result, reason)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """)
                .params(message.sourceId(), message.type(), message.storeId(), message.orderId(),
                        confirmation == null ? null : confirmation.confirmationId(),
                        confirmation == null ? null : confirmation.result().name(),
                        confirmation == null ? null : confirmation.reason())
                .update();
    }

    public Optional<ProcessedMessage> findProcessed(UUID sourceId) {
        return jdbc.sql("SELECT * FROM processed_message WHERE source_id = ?")
                .param(sourceId)
                .query((rs, row) -> new ProcessedMessage(sourceId, rs.getString("type"), rs.getLong("store_id"),
                        rs.getString("order_id"), toConfirmation(rs, "confirmation_id", "result", "reason")))
                .optional();
    }

    public Optional<Order> find(String orderId) {
        return jdbc.sql(SELECT_ORDER + "WHERE order_id = ?")
                .param(orderId)
                .query((rs, row) -> toOrder(rs))
                .optional();
    }

    // Locks the row so confirmation and expiry cannot overlap
    public Optional<Order> lock(String orderId) {
        return jdbc.sql(SELECT_ORDER + "WHERE order_id = ? FOR UPDATE")
                .param(orderId)
                .query((rs, row) -> toOrder(rs))
                .optional();
    }

    public List<Order> findByStore(long storeId, int limit, long offset) {
        return jdbc.sql(SELECT_ORDER + "WHERE store_id = ? ORDER BY created_at DESC, order_id DESC LIMIT ? OFFSET ?")
                .params(storeId, limit, offset)
                .query((rs, row) -> toOrder(rs))
                .list();
    }

    public long countByStore(long storeId) {
        return jdbc.sql("SELECT count(*) FROM customer_order WHERE store_id = ?")
                .param(storeId)
                .query(Long.class)
                .single();
    }

    // False when the order is no longer PENDING
    public boolean markCreated(String orderId, BigDecimal total, Instant expiresAt, List<Reservation.Line> lines) {
        boolean updated = jdbc.sql(recording("""
                        UPDATE customer_order SET status = 'CREATED', total = ?, expires_at = ?
                        WHERE order_id = ? AND status = 'PENDING'
                        """, OrderEventType.ORDER_CREATED, "NULL"))
                .params(total, Timestamp.from(expiresAt), orderId)
                .update() == 1;
        if (updated) {
            for (Reservation.Line line : lines) {
                jdbc.sql("UPDATE order_line SET sku = ?, product_name = ?, unit_price = ? WHERE order_id = ? AND product_id = ?")
                        .params(line.sku(), line.name(), line.unitPrice(), orderId, line.productId())
                        .update();
            }
        }
        return updated;
    }

    public void markRejected(String orderId, String reason, StockAction action) {
        jdbc.sql(recording("""
                        UPDATE customer_order SET status = 'REJECTED', rejection_reason = ?, stock_action = ?
                        WHERE order_id = ? AND status = 'PENDING'
                        """, OrderEventType.ORDER_REJECTED, "rejection_reason"))
                .params(reason, action == null ? null : action.name(), orderId)
                .update();
    }

    public void markConfirmed(String orderId, Instant now) {
        jdbc.sql(recording("""
                        UPDATE customer_order SET status = 'CONFIRMED', confirmed_at = ?, stock_action = 'COMMIT'
                        WHERE order_id = ?
                        """, OrderEventType.ORDER_CONFIRMED, "NULL"))
                .params(Timestamp.from(now), orderId)
                .update();
    }

    public void markCancelled(String orderId, Instant now, CancellationReason reason) {
        jdbc.sql(recording("""
                        UPDATE customer_order SET status = 'CANCELLED', cancelled_at = ?, cancellation_reason = ?,
                            stock_action = 'RELEASE'
                        WHERE order_id = ? AND status = 'CREATED'
                        """, OrderEventType.ORDER_CANCELLED, "cancellation_reason"))
                .params(Timestamp.from(now), reason.name(), orderId)
                .update();
    }

    public void saveConfirmation(String orderId, Confirmation confirmation) {
        jdbc.sql("""
                        UPDATE customer_order SET confirmation_id = ?, confirmation_result = ?, confirmation_reason = ?
                        WHERE order_id = ?
                        """)
                .params(confirmation.confirmationId(), confirmation.result().name(), confirmation.reason(), orderId)
                .update();
    }

    public int cancelExpired(Instant now) {
        return jdbc.sql(recording("""
                        UPDATE customer_order SET status = 'CANCELLED', cancelled_at = :now, cancellation_reason = 'EXPIRED',
                            stock_action = 'RELEASE'
                        WHERE status = 'CREATED' AND expires_at <= :now
                        """, OrderEventType.ORDER_CANCELLED, "cancellation_reason"))
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<String> findPendingBefore(Instant limit) {
        return jdbc.sql("SELECT order_id FROM customer_order WHERE status = 'PENDING' AND created_at < ? ORDER BY created_at LIMIT 50")
                .param(Timestamp.from(limit))
                .query(String.class)
                .list();
    }

    // Least recently attempted first, so failing orders cannot starve the rest
    public List<String> findWithStockAction() {
        return jdbc.sql("""
                        SELECT order_id FROM customer_order WHERE stock_action IS NOT NULL
                        ORDER BY stock_attempted_at NULLS FIRST, created_at LIMIT 50
                        """)
                .query(String.class)
                .list();
    }

    public Optional<StockAction> findStockAction(String orderId) {
        return jdbc.sql("SELECT stock_action FROM customer_order WHERE order_id = ? AND stock_action IS NOT NULL")
                .param(orderId)
                .query(String.class)
                .optional()
                .map(StockAction::valueOf);
    }

    public void markStockAttempt(String orderId, Instant now) {
        jdbc.sql("UPDATE customer_order SET stock_attempted_at = ? WHERE order_id = ?")
                .params(Timestamp.from(now), orderId)
                .update();
    }

    public void clearStockAction(String orderId) {
        jdbc.sql("UPDATE customer_order SET stock_action = NULL WHERE order_id = ?")
                .param(orderId)
                .update();
    }

    // The change and its event are one statement, so neither can be saved without the other
    private static String recording(String update, OrderEventType type, String reason) {
        return """
                WITH changed AS (%s RETURNING order_id, cancellation_reason, rejection_reason)
                INSERT INTO outbox_event (order_id, type, reason)
                SELECT order_id, '%s', %s FROM changed
                """.formatted(update, type.name(), reason);
    }

    private List<OrderLine> findLines(String orderId) {
        return jdbc.sql("SELECT * FROM order_line WHERE order_id = ? ORDER BY product_id")
                .param(orderId)
                .query((rs, row) -> {
                    BigDecimal price = rs.getBigDecimal("unit_price");
                    int quantity = rs.getInt("quantity");
                    return new OrderLine(rs.getLong("product_id"), rs.getString("sku"), rs.getString("product_name"),
                            quantity, price, price == null ? null : price.multiply(BigDecimal.valueOf(quantity)));
                })
                .list();
    }

    private Order toOrder(ResultSet rs) throws SQLException {
        String orderId = rs.getString("order_id");
        return new Order(orderId, rs.getObject("source_id", UUID.class), rs.getLong("store_id"),
                rs.getLong("site_id"), rs.getString("country_code"), OrderStatus.valueOf(rs.getString("status")),
                rs.getString("currency"), rs.getBigDecimal("total"), findLines(orderId),
                instant(rs, "created_at"), instant(rs, "expires_at"), instant(rs, "confirmed_at"),
                instant(rs, "cancelled_at"), cancellationReason(rs), rs.getString("rejection_reason"),
                toConfirmation(rs, "confirmation_id", "confirmation_result", "confirmation_reason"));
    }

    private static Confirmation toConfirmation(ResultSet rs, String id, String result, String reason) throws SQLException {
        String value = rs.getString(result);
        return value == null ? null : new Confirmation(rs.getString(id), Result.valueOf(value), rs.getString(reason));
    }

    private static CancellationReason cancellationReason(ResultSet rs) throws SQLException {
        String value = rs.getString("cancellation_reason");
        return value == null ? null : CancellationReason.valueOf(value);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}

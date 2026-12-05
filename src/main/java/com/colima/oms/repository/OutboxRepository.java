package com.colima.oms.repository;

import com.colima.oms.model.OrderEvent;
import com.colima.oms.model.PendingEvent;
import com.colima.oms.model.enums.OrderEventType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

// Reads the outbox; rows are written by OrderRepository together with each change
@Repository
public class OutboxRepository {

    private final JdbcClient jdbc;

    public OutboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<PendingEvent> findPending(int limit) {
        return jdbc.sql("""
                        SELECT e.id, e.event_id, e.type, e.reason, e.created_at, o.order_id, o.country_code,
                               o.store_id, o.user_id, o.total, o.currency
                        FROM outbox_event e JOIN customer_order o ON o.order_id = e.order_id
                        WHERE e.published_at IS NULL ORDER BY e.id LIMIT ?
                        """)
                .param(limit)
                .query((rs, row) -> new PendingEvent(rs.getLong("id"), new OrderEvent(1,
                        rs.getObject("event_id", UUID.class), OrderEventType.valueOf(rs.getString("type")),
                        rs.getTimestamp("created_at").toInstant(), rs.getString("order_id"),
                        rs.getString("country_code"), rs.getLong("store_id"), rs.getLong("user_id"),
                        rs.getBigDecimal("total"), rs.getString("currency"), rs.getString("reason"))))
                .list();
    }

    public void markPublished(long id, Instant now) {
        jdbc.sql("UPDATE outbox_event SET published_at = ? WHERE id = ?")
                .params(Timestamp.from(now), id)
                .update();
    }
}

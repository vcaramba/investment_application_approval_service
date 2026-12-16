package com.investment.approval.event.outbox;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OutboxRepository {

    private final JdbcTemplate jdbc;

    public OutboxRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(OutboxEvent event) {
        jdbc.update("""
            INSERT INTO outbox_events
                (id, application_id, event_type, payload, created_at)
            VALUES (?, ?, ?, CAST(? AS jsonb), ?)
            """,
            event.id(), event.applicationId(), event.eventType(), event.payload(),
            event.createdAt().atOffset(ZoneOffset.UTC));
    }

    /** Must be called inside a transaction that remains open until the attempt finishes. */
    public Optional<OutboxEvent> findNextReadyForUpdate() {
        return jdbc.query("""
            SELECT id, application_id, event_type, payload, created_at, retry_count
            FROM outbox_events
            WHERE status = 'PENDING' AND next_attempt_at <= CURRENT_TIMESTAMP
            ORDER BY next_attempt_at, created_at, id
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """,
            (rs, rowNum) -> new OutboxEvent(
                rs.getObject("id", UUID.class),
                rs.getLong("application_id"),
                rs.getString("event_type"),
                rs.getString("payload"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getInt("retry_count")
            )).stream().findFirst();
    }

    public void markSent(UUID eventId) {
        requireOne(jdbc.update("""
            UPDATE outbox_events
            SET status = 'SENT', published_at = clock_timestamp()
            WHERE id = ? AND status = 'PENDING'
            """, eventId));
    }

    public void scheduleRetry(UUID eventId, long delaySeconds) {
        requireOne(jdbc.update("""
            UPDATE outbox_events
            SET retry_count = retry_count + 1,
                next_attempt_at = clock_timestamp() + CAST(? AS bigint) * INTERVAL '1 second'
            WHERE id = ? AND status = 'PENDING'
            """, delaySeconds, eventId));
    }

    private void requireOne(int affectedRows) {
        if (affectedRows != 1) {
            throw new IllegalStateException("Expected exactly one pending outbox event");
        }
    }
}

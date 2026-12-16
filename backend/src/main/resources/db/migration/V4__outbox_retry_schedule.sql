-- Keep previously applied migrations unchanged.
-- Distinguish eligible events from events waiting for a retry.
ALTER TABLE outbox_events
    ADD COLUMN next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;

DROP INDEX outbox_pending_idx;

CREATE INDEX outbox_pending_idx
    ON outbox_events (next_attempt_at, created_at, id)
    WHERE status = 'PENDING';

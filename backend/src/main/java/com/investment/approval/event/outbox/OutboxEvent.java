package com.investment.approval.event.outbox;

import java.time.Instant;
import java.util.UUID;

/** An immutable snapshot of an outbox row selected for delivery. */
public record OutboxEvent(
    UUID id,
    long applicationId,
    String eventType,
    String payload,
    Instant createdAt,
    int retryCount
) {
}

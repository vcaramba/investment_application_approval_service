package com.investment.approval.event;

import com.investment.approval.event.outbox.OutboxEvent;

public interface EventPublisher {

    /** Returns only after a positive broker confirmation and successful routing. */
    void publish(OutboxEvent event);
}

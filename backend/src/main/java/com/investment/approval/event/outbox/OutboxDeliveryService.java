package com.investment.approval.event.outbox;

import com.investment.approval.event.EventDeliveryException;
import com.investment.approval.event.EventPublisher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(OutboxDeliveryService.class);

    private final OutboxRepository repository;
    private final EventPublisher publisher;

    public OutboxDeliveryService(OutboxRepository repository, EventPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }

    public enum Result { EMPTY, SENT, RETRY }

    // Each attempt owns a separate short transaction and a single outbox row lock.
    // The IA transaction is already committed and is not held open by messaging.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Result deliverNext() {
        var next = repository.findNextReadyForUpdate();
        if (next.isEmpty()) {
            return Result.EMPTY;
        }
        OutboxEvent event = next.orElseThrow();

        try {
            publisher.publish(event);
        } catch (EventDeliveryException e) {
            long delaySeconds = Math.min(300L, 5L << Math.min(event.retryCount(), 6));
            repository.scheduleRetry(event.id(), delaySeconds);
            log.atWarn()
                .addKeyValue("eventId", event.id())
                .addKeyValue("applicationId", event.applicationId())
                .addKeyValue("retryCount", event.retryCount() + 1)
                .addKeyValue("retryDelaySeconds", delaySeconds)
                .addKeyValue("reason", e.getMessage())
                .log("Outbox publication will be retried");
            return Result.RETRY;
        }

        // If this DB update/commit fails after the ack, the row becomes eligible again.
        // Duplicate delivery is possible; consumers deduplicate by the stable eventId.
        repository.markSent(event.id());
        log.atInfo()
            .addKeyValue("eventId", event.id())
            .addKeyValue("applicationId", event.applicationId())
            .log("Outbox broker confirmation received; marking event sent");
        return Result.SENT;
    }
}

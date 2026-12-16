package com.investment.approval.event.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.investment.approval.domain.InvestmentApplication;
import com.investment.approval.event.InvestmentApplicationFinalizedEvent;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutboxWriter {

    private final OutboxRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxWriter(OutboxRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    // Never open a separate transaction for the event: it must commit with the IA.
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordFinalization(InvestmentApplication application, long receivedApprovals) {
        if (application.isPending()) {
            throw new IllegalArgumentException("Only a final application can emit a finalization event");
        }

        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        var event = new InvestmentApplicationFinalizedEvent(
            eventId,
            InvestmentApplicationFinalizedEvent.TYPE,
            1,
            application.getId(),
            application.getStatus(),
            application.getRequester(),
            application.getRequiredApprovals(),
            receivedApprovals,
            occurredAt.toString()
        );

        try {
            repository.insert(new OutboxEvent(
                eventId, application.getId(), event.eventType(),
                objectMapper.writeValueAsString(event), occurredAt, 0
            ));
        } catch (JsonProcessingException e) {
            // An unchecked exception rolls back the decision, status and outbox insert together.
            throw new IllegalStateException("Could not serialize finalization event", e);
        }
    }
}

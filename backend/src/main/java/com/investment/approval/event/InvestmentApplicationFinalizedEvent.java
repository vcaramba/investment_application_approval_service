package com.investment.approval.event;

import com.investment.approval.domain.ApplicationStatus;

import java.util.UUID;

/** Versioned JSON contract for another system, independent of persistence entities. */
public record InvestmentApplicationFinalizedEvent(
    UUID eventId,
    String eventType,
    int schemaVersion,
    long applicationId,
    ApplicationStatus status,
    String requester,
    int requiredApprovals,
    long receivedApprovals,
    String occurredAt
) {
    public static final String TYPE = "INVESTMENT_APPLICATION_FINALIZED";
}

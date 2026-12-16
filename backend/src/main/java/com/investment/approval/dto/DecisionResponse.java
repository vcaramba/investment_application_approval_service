package com.investment.approval.dto;

import com.investment.approval.domain.Decision;
import com.investment.approval.domain.DecisionType;

import java.time.Instant;

public record DecisionResponse(
        Long id,
        String approver,
        DecisionType decision,
        String comment,
        Instant createdAt
) {
    public static DecisionResponse from(Decision decision) {
        return new DecisionResponse(
            decision.getId(),
            decision.getApprover(),
            decision.getDecisionType(),
            decision.getComment(),
            decision.getCreatedAt()
        );
    }
}

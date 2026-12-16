package com.investment.approval.dto;

import com.investment.approval.domain.ApplicationStatus;

public record DecisionResultResponse(
        Long applicationId,
        ApplicationStatus status,
        int requiredApprovals,
        long receivedApprovals,
        DecisionResponse decision
) {
}

package com.investment.approval.dto;

import java.util.List;

public record InvestmentApplicationDetailsResponse(
        InvestmentApplicationResponse application,
        long receivedApprovals,
        List<DecisionResponse> decisions
) {
}

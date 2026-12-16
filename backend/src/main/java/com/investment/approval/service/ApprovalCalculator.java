package com.investment.approval.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ApprovalCalculator {

    private static final BigDecimal AMOUNT_PER_APPROVER = new BigDecimal("1000");

    private ApprovalCalculator() {
    }

    public static int calculateRequiredApprovals(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }

        return amount.divide(AMOUNT_PER_APPROVER, 0, RoundingMode.CEILING)
            .intValueExact();
    }
}

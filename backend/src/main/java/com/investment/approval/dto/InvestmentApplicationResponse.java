package com.investment.approval.dto;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.Category;
import com.investment.approval.domain.CostCenter;
import com.investment.approval.domain.InvestmentApplication;

import java.math.BigDecimal;
import java.time.Instant;

public record InvestmentApplicationResponse(
        Long id,
        String title,
        String description,
        BigDecimal amount,
        String currency,
        CategoryResponse category,
        CostCenterResponse costCenter,
        String requester,
        ApplicationStatus status,
        int requiredApprovals,
        Instant createdAt
) {
    // Map while the persistence context is open (lazy associations).
    public static InvestmentApplicationResponse from(InvestmentApplication application) {
        CostCenter center = application.getCostCenter();
        Category category = center.getCategory();

        return new InvestmentApplicationResponse(
            application.getId(),
            application.getTitle(),
            application.getDescription(),
            application.getAmount(),
            application.getCurrency(),
            new CategoryResponse(category.getId(), category.getName()),
            new CostCenterResponse(center.getId(), center.getName(), category.getId()),
            application.getRequester(),
            application.getStatus(),
            application.getRequiredApprovals(),
            application.getCreatedAt()
        );
    }
}

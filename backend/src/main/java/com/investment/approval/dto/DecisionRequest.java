package com.investment.approval.dto;

import com.investment.approval.domain.DecisionType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DecisionRequest(
        @NotNull DecisionType decision,
        @Size(max = 2000) String comment
) {
}

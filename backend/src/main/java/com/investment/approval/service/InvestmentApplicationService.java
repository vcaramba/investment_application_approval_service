package com.investment.approval.service;

import com.investment.approval.domain.CostCenter;
import com.investment.approval.domain.InvestmentApplication;
import com.investment.approval.dto.CreateInvestmentApplicationRequest;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.exception.InvalidRequestException;
import com.investment.approval.repository.CostCenterRepository;
import com.investment.approval.repository.InvestmentApplicationRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Currency;

@Service
@Validated
public class InvestmentApplicationService {

    private final CostCenterRepository costCenterRepository;
    private final InvestmentApplicationRepository applicationRepository;

    public InvestmentApplicationService(
            CostCenterRepository costCenterRepository,
            InvestmentApplicationRepository applicationRepository) {
        this.costCenterRepository = costCenterRepository;
        this.applicationRepository = applicationRepository;
    }

    @Transactional
    public InvestmentApplicationResponse create(
            @NotNull @Valid CreateInvestmentApplicationRequest request,
            @NotBlank @Size(max = 120) String requester) {

        validateCurrency(request.currency());

        CostCenter costCenter = costCenterRepository
            .findByIdAndCategory_Id(request.costCenterId(), request.categoryId())
            .orElseThrow(() -> new InvalidRequestException(
                "Cost center does not exist or does not belong to the selected category"
            ));

        int requiredApprovals =
            ApprovalCalculator.calculateRequiredApprovals(request.amount());

        InvestmentApplication application = new InvestmentApplication(
            costCenter,
            request.title().strip(),
            request.description(),
            request.amount(),
            request.currency(),
            requester,
            requiredApprovals
        );

        InvestmentApplication saved = applicationRepository.save(application);
        return InvestmentApplicationResponse.from(saved);
    }

    private void validateCurrency(String code) {
        Currency currency;
        try {
            currency = Currency.getInstance(code);
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Unknown ISO 4217 currency code");
        }

        if (currency.getDefaultFractionDigits() < 0) {
            throw new InvalidRequestException("Currency must be a monetary currency");
        }
    }
}

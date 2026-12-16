package com.investment.approval.service;

import com.investment.approval.domain.Decision;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.domain.InvestmentApplication;
import com.investment.approval.dto.DecisionRequest;
import com.investment.approval.dto.DecisionResponse;
import com.investment.approval.dto.DecisionResultResponse;
import com.investment.approval.event.outbox.OutboxWriter;
import com.investment.approval.exception.DecisionConflictException;
import com.investment.approval.exception.ForbiddenOperationException;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.repository.DecisionRepository;
import com.investment.approval.repository.InvestmentApplicationRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class ApprovalService {

    private final InvestmentApplicationRepository applicationRepository;
    private final DecisionRepository decisionRepository;
    private final OutboxWriter outboxWriter;

    public ApprovalService(
            InvestmentApplicationRepository applicationRepository,
            DecisionRepository decisionRepository,
            OutboxWriter outboxWriter) {
        this.applicationRepository = applicationRepository;
        this.decisionRepository = decisionRepository;
        this.outboxWriter = outboxWriter;
    }

    @Transactional
    public DecisionResultResponse recordDecision(
            @NotNull @Positive Long applicationId,
            @NotNull @Valid DecisionRequest request,
            @NotBlank @Size(max = 120) String approver) {

        // Acquire the parent-row lock before checking status or existing decisions.
        InvestmentApplication application = applicationRepository
            .findByIdForUpdate(applicationId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Investment application not found: " + applicationId
            ));

        if (application.getRequester().equals(approver)) {
            throw new ForbiddenOperationException(
                "Requesters cannot decide on their own applications"
            );
        }

        if (!application.isPending()) {
            throw new DecisionConflictException(
                "Application has already reached a final status"
            );
        }

        if (decisionRepository.existsByApplication_IdAndApprover(applicationId, approver)) {
            throw new DecisionConflictException(
                "Approver has already recorded a decision for this application"
            );
        }

        Decision saved = decisionRepository.saveAndFlush(new Decision(
            application,
            approver,
            request.decision(),
            request.comment()
        ));

        // The newly inserted decision is visible to this transaction.
        long receivedApprovals = decisionRepository.countByApplication_IdAndDecisionType(
            applicationId, DecisionType.APPROVE
        );

        if (request.decision() == DecisionType.REJECT) {
            application.reject();
        } else if (receivedApprovals >= application.getRequiredApprovals()) {
            application.approve();
        }

        // Only a transition out of PENDING creates an event. Earlier guards reject
        // all later decisions, and the row lock serializes concurrent finalization.
        if (!application.isPending()) {
            outboxWriter.recordFinalization(application, receivedApprovals);
        }

        // JPA dirty checking and the JDBC outbox insert share the same transaction.
        return new DecisionResultResponse(
            application.getId(),
            application.getStatus(),
            application.getRequiredApprovals(),
            receivedApprovals,
            DecisionResponse.from(saved)
        );
    }
}

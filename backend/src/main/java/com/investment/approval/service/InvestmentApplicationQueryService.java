package com.investment.approval.service;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.Decision;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.domain.InvestmentApplication;
import com.investment.approval.dto.DecisionResponse;
import com.investment.approval.dto.InvestmentApplicationDetailsResponse;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.dto.PageResponse;
import com.investment.approval.exception.InvalidRequestException;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.repository.DecisionRepository;
import com.investment.approval.repository.InvestmentApplicationRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class InvestmentApplicationQueryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Sort SORT = Sort.by(
        Sort.Order.desc("createdAt"), Sort.Order.desc("id")
    );

    private final InvestmentApplicationRepository applicationRepository;
    private final DecisionRepository decisionRepository;

    public InvestmentApplicationQueryService(
            InvestmentApplicationRepository applicationRepository,
            DecisionRepository decisionRepository) {
        this.applicationRepository = applicationRepository;
        this.decisionRepository = decisionRepository;
    }

    /**
     * The username and canViewAll flag come from authenticated server-side identity,
     * never from query parameters supplied by the client.
     */
    public PageResponse<InvestmentApplicationResponse> list(
            String username, boolean canViewAll, ApplicationStatus status, int page, int size) {

        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE
                || (long) page * size > Integer.MAX_VALUE) {
            throw new InvalidRequestException(
                "Page must be non-negative, size must be between 1 and 100, and offset must be supported"
            );
        }

        Pageable pageable = PageRequest.of(page, size, SORT);
        Page<InvestmentApplication> applications;

        if (canViewAll) {
            applications = status == null
                ? applicationRepository.findAll(pageable)
                : applicationRepository.findAllByStatus(status, pageable);
        } else {
            applications = status == null
                ? applicationRepository.findAllByRequester(username, pageable)
                : applicationRepository.findAllByRequesterAndStatus(username, status, pageable);
        }

        return PageResponse.from(applications.map(InvestmentApplicationResponse::from));
    }

    public InvestmentApplicationDetailsResponse get(
            Long applicationId, String username, boolean canViewAll) {

        if (applicationId == null || applicationId <= 0) {
            throw new InvalidRequestException("Application ID must be positive");
        }

        // Deliberately return the same response for missing and inaccessible IDs.
        InvestmentApplication application = applicationRepository.findById(applicationId)
            .filter(ia -> canViewAll || ia.getRequester().equals(username))
            .orElseThrow(() -> new ResourceNotFoundException(
                "Investment application not found: " + applicationId
            ));

        List<Decision> decisions = decisionRepository
            .findAllByApplication_IdOrderByCreatedAtAsc(applicationId)
            .stream()
            .sorted(Comparator.comparing(Decision::getCreatedAt)
                .thenComparing(Decision::getId))
            .toList();

        long receivedApprovals = decisions.stream()
            .filter(decision -> decision.getDecisionType() == DecisionType.APPROVE)
            .count();

        return new InvestmentApplicationDetailsResponse(
            InvestmentApplicationResponse.from(application),
            receivedApprovals,
            decisions.stream().map(DecisionResponse::from).toList()
        );
    }
}

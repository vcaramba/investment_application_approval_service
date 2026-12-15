package com.investment.approval.repository;

import com.investment.approval.domain.Decision;
import com.investment.approval.domain.DecisionType;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DecisionRepository
        extends JpaRepository<Decision, Long> {

    List<Decision> findAllByApplication_IdOrderByCreatedAtAsc(
        Long applicationId
    );

    boolean existsByApplication_IdAndApprover(
        Long applicationId,
        String approver
    );

    long countByApplication_IdAndDecisionType(
        Long applicationId,
        DecisionType decisionType
    );
}
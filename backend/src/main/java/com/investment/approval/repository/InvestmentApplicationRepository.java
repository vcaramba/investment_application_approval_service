package com.investment.approval.repository;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.InvestmentApplication;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InvestmentApplicationRepository
        extends JpaRepository<InvestmentApplication, Long> {

    // Fetch both to-one reference associations for DTO mapping, not decisions.
    @Override
    @EntityGraph(attributePaths = {"costCenter", "costCenter.category"})
    Page<InvestmentApplication> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"costCenter", "costCenter.category"})
    Optional<InvestmentApplication> findById(Long id);

    @EntityGraph(attributePaths = {"costCenter", "costCenter.category"})
    Page<InvestmentApplication> findAllByStatus(
        ApplicationStatus status,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"costCenter", "costCenter.category"})
    Page<InvestmentApplication> findAllByRequester(
        String requester,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"costCenter", "costCenter.category"})
    Page<InvestmentApplication> findAllByRequesterAndStatus(
        String requester,
        ApplicationStatus status,
        Pageable pageable
    );

    // Keep the approval workflow's write-lock query separate from read graphs.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT ia
        FROM InvestmentApplication ia
        WHERE ia.id = :id
        """)
    Optional<InvestmentApplication> findByIdForUpdate(
        @Param("id") Long id
    );
}

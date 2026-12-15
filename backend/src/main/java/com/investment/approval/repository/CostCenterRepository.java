package com.investment.approval.repository;

import com.investment.approval.domain.CostCenter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CostCenterRepository
        extends JpaRepository<CostCenter, Long> {

    List<CostCenter> findAllByCategory_IdOrderByNameAsc(
        Long categoryId
    );

    Optional<CostCenter> findByIdAndCategory_Id(
        Long id,
        Long categoryId
    );
}
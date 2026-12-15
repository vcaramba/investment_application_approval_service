package com.investment.approval.repository;

import com.investment.approval.domain.Category;
import com.investment.approval.domain.CostCenter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class CostCenterRepositoryTest
        extends AbstractRepositoryTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CostCenterRepository costCenterRepository;

    private Category itCategory;
    private Category logisticsCategory;

    private CostCenter hardware;
    private CostCenter software;
    private CostCenter transportation;

    @BeforeEach
    void setUp() {
        itCategory = categoryRepository.save(
            new Category("Test IT")
        );

        logisticsCategory = categoryRepository.save(
            new Category("Test Logistics")
        );

        hardware = costCenterRepository.save(
            new CostCenter(itCategory, "Hardware")
        );

        software = costCenterRepository.save(
            new CostCenter(itCategory, "Software")
        );

        transportation = costCenterRepository.save(
            new CostCenter(logisticsCategory, "Transportation")
        );
    }

    @Test
    void shouldFindCostCentersByCategoryOrderedByName() {
        var result = costCenterRepository
            .findAllByCategory_IdOrderByNameAsc(
                itCategory.getId()
            );

        assertThat(result)
            .extracting(CostCenter::getName)
            .containsExactly("Hardware", "Software");
    }

    @Test
    void shouldFindCostCenterWhenCategoryMatches() {
        var result = costCenterRepository
            .findByIdAndCategory_Id(
                hardware.getId(),
                itCategory.getId()
            );

        assertThat(result).isPresent();

        assertThat(result.orElseThrow().getId())
            .isEqualTo(hardware.getId());
    }

    @Test
    void shouldNotFindCostCenterWhenCategoryDoesNotMatch() {
        var result = costCenterRepository
            .findByIdAndCategory_Id(
                transportation.getId(),
                itCategory.getId()
            );

        assertThat(result).isEmpty();
    }

    @Test
    void shouldReturnEmptyListForCategoryWithoutCostCenters() {
        Category emptyCategory = categoryRepository.save(
            new Category("Test Empty Category")
        );

        var result = costCenterRepository
            .findAllByCategory_IdOrderByNameAsc(
                emptyCategory.getId()
            );

        assertThat(result).isEmpty();
    }
}
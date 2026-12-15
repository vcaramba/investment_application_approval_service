package com.investment.approval.repository;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.Category;
import com.investment.approval.domain.CostCenter;
import com.investment.approval.domain.InvestmentApplication;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class InvestmentApplicationRepositoryTest
        extends AbstractRepositoryTest {

    @Autowired
    private InvestmentApplicationRepository applicationRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CostCenterRepository costCenterRepository;

    @Autowired
    private EntityManager entityManager;

    private CostCenter costCenter;

    @BeforeEach
    void setUp() {
        Category category = categoryRepository.save(
            new Category("Test IT")
        );

        costCenter = costCenterRepository.save(
            new CostCenter(category, "Hardware")
        );
    }

    private InvestmentApplication createApplication(
            String title,
            String requester,
            ApplicationStatus status) {

        InvestmentApplication application =
            new InvestmentApplication(
                costCenter,
                title,
                "Test description",
                new BigDecimal("2500.00"),
                "EUR",
                requester,
                3
            );

        switch (status) {
            case APPROVED -> application.approve();
            case REJECTED -> application.reject();
            case PENDING -> {
                // Initial status is already PENDING.
            }
        }

        return applicationRepository.save(application);
    }

    @Test
    void shouldPersistAndRetrieveApplication() {
        InvestmentApplication saved = createApplication(
            "New laptops",
            "requester1",
            ApplicationStatus.PENDING
        );

        entityManager.flush();
        entityManager.clear();

        InvestmentApplication result = applicationRepository
            .findById(saved.getId())
            .orElseThrow();

        assertThat(result.getTitle()).isEqualTo("New laptops");

        assertThat(result.getDescription()).isEqualTo("Test description");

        assertThat(result.getAmount()).isEqualByComparingTo("2500.00");

        assertThat(result.getCurrency()).isEqualTo("EUR");

        assertThat(result.getRequester()).isEqualTo("requester1");

        assertThat(result.getStatus()).isEqualTo(ApplicationStatus.PENDING);

        assertThat(result.getRequiredApprovals()).isEqualTo(3);

        assertThat(result.getCreatedAt()).isNotNull();

        assertThat(result.getCostCenter().getId()).isEqualTo(costCenter.getId());

        assertThat(result.getCostCenter()
            .getCategory().getName())
            .isEqualTo("Test IT");
    }

    @ParameterizedTest
    @EnumSource(ApplicationStatus.class)
    void shouldFilterApplicationsByStatus(
            ApplicationStatus status) {

        for (ApplicationStatus current : ApplicationStatus.values()) {

            createApplication(
                current.name() + " application",
                "requester1",
                current
            );
        }

        var result = applicationRepository.findAllByStatus(status,
            Pageable.unpaged()
        );

        assertThat(result.getContent())
            .extracting(InvestmentApplication::getStatus)
            .containsExactly(status);
    }

    @Test
    void shouldFilterApplicationsByRequester() {
        createApplication("Application 1", "requester1",
            ApplicationStatus.PENDING
        );

        createApplication("Application 2","requester1",
            ApplicationStatus.APPROVED
        );

        createApplication(
            "Application 3",
            "requester2",
            ApplicationStatus.PENDING
        );

        var result = applicationRepository.findAllByRequester(
            "requester1",
            Pageable.unpaged()
        );

        assertThat(result.getContent())
            .extracting(InvestmentApplication::getTitle)
            .containsExactlyInAnyOrder("Application 1",
            "Application 2");
    }

    @Test
    void shouldFilterByRequesterAndStatus() {
        createApplication(
            "Investment application",
            "requester1",
            ApplicationStatus.PENDING
        );

        createApplication(
            "Wrong status",
            "requester1",
            ApplicationStatus.APPROVED
        );

        createApplication(
            "Wrong requester",
            "requester2",
            ApplicationStatus.PENDING
        );

        var result = applicationRepository
            .findAllByRequesterAndStatus(
                "requester1",
                ApplicationStatus.PENDING,
                Pageable.unpaged()
            );

        assertThat(result.getContent())
            .extracting(InvestmentApplication::getTitle)
            .containsExactly("Investment application");
    }

    @Test
    void shouldReturnEmptyPageForUnknownRequester() {
        createApplication(
            "Existing application",
            "requester1",
            ApplicationStatus.PENDING
        );

        var result = applicationRepository.findAllByRequester(
            "unknown-requester",
            PageRequest.of(0, 10)
        );

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void shouldPaginateApplications() {
        for (int i = 1; i <= 5; i++) {
            createApplication(
                "Application " + i,
                "requester1",
                ApplicationStatus.PENDING
            );
        }

        Sort sort = Sort.by("id").ascending();

        var firstPage = applicationRepository
            .findAllByRequester(
                "requester1",
                PageRequest.of(0, 2, sort)
            );

        var secondPage = applicationRepository
            .findAllByRequester(
                "requester1",
                PageRequest.of(1, 2, sort)
            );

        var lastPage = applicationRepository
            .findAllByRequester(
                "requester1",
                PageRequest.of(2, 2, sort)
            );

        assertThat(firstPage.getTotalElements())
            .isEqualTo(5);

        assertThat(firstPage.getTotalPages())
            .isEqualTo(3);

        assertThat(firstPage.getContent())
            .extracting(InvestmentApplication::getTitle)
            .containsExactly(
                "Application 1",
                "Application 2"
            );

        assertThat(secondPage.getContent())
            .extracting(InvestmentApplication::getTitle)
            .containsExactly(
                "Application 3",
                "Application 4"
            );

        assertThat(lastPage.getContent())
            .extracting(InvestmentApplication::getTitle)
            .containsExactly("Application 5");

        assertThat(firstPage.hasNext()).isTrue();
        assertThat(firstPage.isLast()).isFalse();
        assertThat(lastPage.hasNext()).isFalse();
        assertThat(lastPage.isLast()).isTrue();
    }

    @Test
    void shouldFindApplicationForUpdate() {
        InvestmentApplication saved = createApplication(
            "Application to lock",
            "requester1",
            ApplicationStatus.PENDING
        );

        entityManager.flush();
        entityManager.clear();

        var result = applicationRepository.findByIdForUpdate(
            saved.getId()
        );

        assertThat(result).isPresent();
        assertThat(result.orElseThrow().getId())
            .isEqualTo(saved.getId());
    }

    @Test
    void shouldReturnEmptyWhenApplicationToLockDoesNotExist() {
        var result = applicationRepository.findByIdForUpdate(Long.MAX_VALUE);
        assertThat(result).isEmpty();
    }
}
package com.investment.approval.repository;

import com.investment.approval.domain.Category;
import com.investment.approval.domain.CostCenter;
import com.investment.approval.domain.Decision;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.domain.InvestmentApplication;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DecisionRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private DecisionRepository decisionRepository;

    @Autowired
    private InvestmentApplicationRepository investmentApplicationRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CostCenterRepository costCenterRepository;

    @Autowired
    private EntityManager entityManager;

    private InvestmentApplication application;
    private InvestmentApplication anotherApplication;

    @BeforeEach
    void setUp() {
        Category category = categoryRepository.save(
            new Category("Test IT")
        );

        CostCenter costCenter = costCenterRepository.save(
            new CostCenter(category, "Hardware")
        );

        application = createApplication(costCenter);
        anotherApplication = createApplication(costCenter);
    }

    private InvestmentApplication createApplication(
            CostCenter costCenter) {

        return investmentApplicationRepository.save(
            new InvestmentApplication(
                costCenter,
                "New laptops",
                "Equipment replacement",
                new BigDecimal("2500.00"),
                "EUR",
                "requester1",
                3
            )
        );
    }

    private Decision saveDecision(InvestmentApplication target,
            String approver,
            DecisionType type) {

        return decisionRepository.save(
            new Decision(
                target,
                approver,
                type,
                "Test comment"
            )
        );
    }

    @Test
    void shouldPersistAndRetrieveDecision() {
        Decision saved = saveDecision(application,
            "approver1",
            DecisionType.APPROVE);

        entityManager.flush();
        entityManager.clear();

        Decision result = decisionRepository
            .findById(saved.getId())
            .orElseThrow();

        assertThat(result.getApprover()).isEqualTo("approver1");
        assertThat(result.getDecisionType()).isEqualTo(DecisionType.APPROVE);

        assertThat(result.getComment()).isEqualTo("Test comment");

        assertThat(result.getApplication().getId())
            .isEqualTo(application.getId());

        assertThat(result.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldReturnDecisionHistoryInChronologicalOrder() {
        saveDecision(application,"approver1",
            DecisionType.APPROVE
        );

        saveDecision(application, "approver2",
            DecisionType.APPROVE
        );

        saveDecision(application, "approver3",
            DecisionType.REJECT
        );

        entityManager.flush();
        entityManager.clear();

        var result = decisionRepository
            .findAllByApplication_IdOrderByCreatedAtAsc(
                application.getId()
            );

        assertThat(result).hasSize(3);

        assertThat(result)
            .extracting(Decision::getCreatedAt)
            .isSorted();

        assertThat(result)
            .extracting(Decision::getApprover)
            .containsExactlyInAnyOrder(
                "approver1",
                "approver2",
                "approver3"
            );
    }

    @Test
    void shouldReturnOnlyDecisionsForSelectedApplication() {
        saveDecision(application, "approver1",
            DecisionType.APPROVE
        );

        saveDecision(anotherApplication, "approver2",
            DecisionType.REJECT
        );

        var result = decisionRepository
            .findAllByApplication_IdOrderByCreatedAtAsc(
                application.getId()
            );

        assertThat(result)
            .extracting(Decision::getApprover)
            .containsExactly("approver1");
    }

    @Test
    void shouldCountOnlyApprovalsForSelectedApplication() {
        saveDecision(
            application,
            "approver1",
            DecisionType.APPROVE
        );

        saveDecision(
            application,
            "approver2",
            DecisionType.APPROVE
        );

        saveDecision(
            application,
            "approver3",
            DecisionType.REJECT
        );

        saveDecision(
            anotherApplication,
            "approver4",
            DecisionType.APPROVE
        );

        long count = decisionRepository
            .countByApplication_IdAndDecisionType(
                application.getId(),
                DecisionType.APPROVE
            );

        assertThat(count).isEqualTo(2);
    }

    @Test
    void shouldDetectExistingDecisionByApprover() {
        saveDecision(application, "approver1",
            DecisionType.APPROVE
        );

        assertThat(
            decisionRepository
                .existsByApplication_IdAndApprover(
                    application.getId(),
                    "approver1"
                )
        ).isTrue();

        assertThat(
            decisionRepository
                .existsByApplication_IdAndApprover(
                    application.getId(),
                    "approver2"
                )
        ).isFalse();

        assertThat(
            decisionRepository
                .existsByApplication_IdAndApprover(
                    anotherApplication.getId(),
                    "approver1"
                )
        ).isFalse();
    }

    @Test
    void shouldPreventDuplicateDecisionBySameApprover() {
        saveDecision(
            application,
            "approver1",
            DecisionType.APPROVE
        );

        decisionRepository.flush();

        Decision duplicate = new Decision(
            application,
            "approver1",
            DecisionType.REJECT,
            "Changed my mind"
        );

        assertThatThrownBy(
            () -> decisionRepository.saveAndFlush(duplicate)
        ).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldAllowSameApproverForDifferentApplications() {
        saveDecision(
            application,
            "approver1",
            DecisionType.APPROVE
        );

        saveDecision(
            anotherApplication,
            "approver1",
            DecisionType.APPROVE
        );

        decisionRepository.flush();

        assertThat(
            decisionRepository
                .existsByApplication_IdAndApprover(
                    application.getId(),
                    "approver1"
                )
        ).isTrue();

        assertThat(
            decisionRepository
                .existsByApplication_IdAndApprover(
                    anotherApplication.getId(),
                    "approver1"
                )
        ).isTrue();
    }
}
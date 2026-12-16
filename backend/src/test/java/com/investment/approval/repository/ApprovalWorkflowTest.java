package com.investment.approval.repository;

import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.Category;
import com.investment.approval.domain.CostCenter;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.domain.InvestmentApplication;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.investment.approval.dto.DecisionRequest;
import com.investment.approval.event.outbox.OutboxRepository;
import com.investment.approval.event.outbox.OutboxWriter;
import com.investment.approval.exception.DecisionConflictException;
import com.investment.approval.exception.ForbiddenOperationException;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.service.ApprovalCalculator;
import com.investment.approval.service.ApprovalService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApprovalWorkflowTest extends AbstractRepositoryTest {

    @Autowired private InvestmentApplicationRepository applicationRepository;
    @Autowired private DecisionRepository decisionRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CostCenterRepository costCenterRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    private ApprovalService service;
    private CostCenter costCenter;

    @BeforeEach
    void setUp() {
        // Reuse the PostgreSQL-backed test transaction and existing repository setup.
        service = new ApprovalService(applicationRepository, decisionRepository,
            new OutboxWriter(new OutboxRepository(jdbcTemplate), new ObjectMapper()));
        Category category = categoryRepository.save(new Category("Workflow Test IT"));
        costCenter = costCenterRepository.save(new CostCenter(category, "Hardware"));
    }

    private InvestmentApplication createApplication(String amount) {
        BigDecimal value = new BigDecimal(amount);
        return applicationRepository.save(new InvestmentApplication(
            costCenter, "Investment", "Test description", value, "EUR", "requester1",
            ApprovalCalculator.calculateRequiredApprovals(value)
        ));
    }

    private DecisionRequest approve() {
        return new DecisionRequest(DecisionType.APPROVE, null);
    }

    private DecisionRequest reject() {
        return new DecisionRequest(DecisionType.REJECT, "Insufficient justification");
    }

    private ApplicationStatus persistedStatus(Long id) {
        entityManager.flush();
        entityManager.clear();
        return applicationRepository.findById(id).orElseThrow().getStatus();
    }

    @Test
    void shouldApproveAfterOneDecisionForAmountUpTo1000() {
        Long id = createApplication("1000").getId();

        var result = service.recordDecision(id, approve(), "approver1");

        assertThat(result.status()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(result.requiredApprovals()).isEqualTo(1);
        assertThat(result.receivedApprovals()).isEqualTo(1);
        assertThat(result.decision().id()).isNotNull();
        assertThat(result.decision().approver()).isEqualTo("approver1");
        assertThat(result.decision().comment()).isNull();
        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.APPROVED);
    }

    @Test
    void shouldRemainPendingUntilTheRequiredNumberOfApprovals() {
        Long id = createApplication("2000.01").getId();

        var first = service.recordDecision(id, approve(), "approver1");
        var second = service.recordDecision(id, approve(), "approver2");

        assertThat(first.status()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(first.receivedApprovals()).isEqualTo(1);
        assertThat(second.status()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(second.receivedApprovals()).isEqualTo(2);
        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.PENDING);

        var third = service.recordDecision(id, approve(), "approver3");
        assertThat(third.status()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(third.receivedApprovals()).isEqualTo(3);
        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(decisionRepository.findAllByApplication_IdOrderByCreatedAtAsc(id))
            .hasSize(3);
    }

    @Test
    void shouldRejectImmediatelyEvenAfterPartialApproval() {
        Long id = createApplication("3000").getId();
        service.recordDecision(id, approve(), "approver1");

        var result = service.recordDecision(id, reject(), "approver2");

        assertThat(result.status()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(result.receivedApprovals()).isEqualTo(1);
        assertThat(result.decision().decision()).isEqualTo(DecisionType.REJECT);
        assertThat(result.decision().comment()).isEqualTo("Insufficient justification");
        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(decisionRepository.findAllByApplication_IdOrderByCreatedAtAsc(id))
            .hasSize(2);
    }

    @ParameterizedTest
    @EnumSource(DecisionType.class)
    void shouldPreventSecondDecisionFromSameApprover(DecisionType secondDecision) {
        Long id = createApplication("2000").getId();
        service.recordDecision(id, approve(), "approver1");

        assertThatThrownBy(() -> service.recordDecision(
            id, new DecisionRequest(secondDecision, null), "approver1"
        )).isInstanceOf(DecisionConflictException.class);

        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.PENDING);
        assertThat(decisionRepository.findAllByApplication_IdOrderByCreatedAtAsc(id))
            .hasSize(1);
    }

    @ParameterizedTest
    @EnumSource(DecisionType.class)
    void shouldForbidRequesterApprovingOrRejectingOwnApplication(DecisionType decision) {
        Long id = createApplication("100").getId();

        assertThatThrownBy(() -> service.recordDecision(
            id, new DecisionRequest(decision, null), "requester1"
        )).isInstanceOf(ForbiddenOperationException.class);

        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.PENDING);
        assertThat(decisionRepository.findAllByApplication_IdOrderByCreatedAtAsc(id)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(DecisionType.class)
    void shouldPreventDecisionsAfterEitherFinalStatus(DecisionType initialDecision) {
        Long id = createApplication("100").getId();
        var first = service.recordDecision(
            id, new DecisionRequest(initialDecision, null), "approver1"
        );
        assertThat(first.status()).isEqualTo(
            initialDecision == DecisionType.APPROVE
                ? ApplicationStatus.APPROVED : ApplicationStatus.REJECTED
        );

        assertThatThrownBy(() -> service.recordDecision(id, approve(), "approver2"))
            .isInstanceOf(DecisionConflictException.class);
        assertThatThrownBy(() -> service.recordDecision(id, reject(), "approver2"))
            .isInstanceOf(DecisionConflictException.class);

        assertThat(persistedStatus(id)).isEqualTo(first.status());
        assertThat(decisionRepository.findAllByApplication_IdOrderByCreatedAtAsc(id))
            .hasSize(1);
    }

    @Test
    void shouldRejectDecisionForNonexistentApplication() {
        assertThatThrownBy(() -> service.recordDecision(
            Long.MAX_VALUE, approve(), "approver1"
        )).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldKeepApplicationPendingIfTenApprovalsAreNotEnough() {
        Long id = createApplication("10000.01").getId();

        for (int i = 1; i <= 10; i++) {
            var result = service.recordDecision(id, approve(), "approver" + i);
            assertThat(result.status()).isEqualTo(ApplicationStatus.PENDING);
            assertThat(result.receivedApprovals()).isEqualTo(i);
        }

        assertThat(persistedStatus(id)).isEqualTo(ApplicationStatus.PENDING);
        assertThat(decisionRepository.findAllByApplication_IdOrderByCreatedAtAsc(id))
            .hasSize(10);
    }
}

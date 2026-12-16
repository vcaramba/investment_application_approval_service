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
import com.investment.approval.dto.DecisionResponse;
import com.investment.approval.dto.InvestmentApplicationResponse;
import com.investment.approval.exception.InvalidRequestException;
import com.investment.approval.exception.ResourceNotFoundException;
import com.investment.approval.service.ApprovalService;
import com.investment.approval.service.InvestmentApplicationQueryService;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InvestmentApplicationQueryTest extends AbstractRepositoryTest {

    @Autowired private InvestmentApplicationRepository applicationRepository;
    @Autowired private DecisionRepository decisionRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CostCenterRepository costCenterRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    private InvestmentApplicationQueryService service;
    private ApprovalService approvalService;
    private CostCenter costCenter;

    @BeforeEach
    void setUp() {
        service = new InvestmentApplicationQueryService(applicationRepository, decisionRepository);
        approvalService = new ApprovalService(applicationRepository, decisionRepository,
            new OutboxWriter(new OutboxRepository(jdbcTemplate), new ObjectMapper()));
        Category category = categoryRepository.save(new Category("Query Test IT"));
        costCenter = costCenterRepository.save(new CostCenter(category, "Hardware"));
    }

    private Long createApplication(String title, String requester, ApplicationStatus status) {
        InvestmentApplication application = new InvestmentApplication(
            costCenter, title, "Test description", new BigDecimal("2000"),
            "EUR", requester, 2
        );
        switch (status) {
            case APPROVED -> application.approve();
            case REJECTED -> application.reject();
            case PENDING -> { }
        }
        // Terminal fixtures are sufficient for testing list/status predicates.
        // The detail/history test uses the real approval workflow.
        return applicationRepository.save(application).getId();
    }

    @Test
    void shouldListOnlyOwnApplicationsForRequester() {
        Long ownPending = createApplication("Own pending", "requester1", ApplicationStatus.PENDING);
        Long ownApproved = createApplication("Own approved", "requester1", ApplicationStatus.APPROVED);
        createApplication("Other", "requester2", ApplicationStatus.PENDING);

        var result = service.list("requester1", false, null, 0, 20);

        assertThat(result.totalElements()).isEqualTo(2);
        assertThat(result.content())
            .extracting(InvestmentApplicationResponse::id)
            .containsExactlyInAnyOrder(ownPending, ownApproved);
    }

    @Test
    void shouldFilterRequesterByOwnerAndStatusTogether() {
        Long expected = createApplication("Own pending", "requester1", ApplicationStatus.PENDING);
        createApplication("Own approved", "requester1", ApplicationStatus.APPROVED);
        createApplication("Other pending", "requester2", ApplicationStatus.PENDING);

        var result = service.list("requester1", false, ApplicationStatus.PENDING, 0, 20);

        assertThat(result.totalElements()).isEqualTo(1);
        assertThat(result.content()).extracting(InvestmentApplicationResponse::id)
            .containsExactly(expected);
    }

    @Test
    void shouldListApplicationsOfAllRequestersForApprover() {
        Long first = createApplication("First", "requester1", ApplicationStatus.PENDING);
        Long second = createApplication("Second", "requester2", ApplicationStatus.REJECTED);

        var result = service.list("approver1", true, null, 0, 20);

        assertThat(result.content()).extracting(InvestmentApplicationResponse::id)
            .contains(first, second);
    }

    @Test
    void shouldFilterAllApplicationsForApprover() {
        Long first = createApplication("First rejected", "requester1", ApplicationStatus.REJECTED);
        Long second = createApplication("Second rejected", "requester2", ApplicationStatus.REJECTED);
        Long pending = createApplication("Pending", "requester1", ApplicationStatus.PENDING);

        var result = service.list("approver1", true, ApplicationStatus.REJECTED, 0, 20);

        assertThat(result.content()).extracting(InvestmentApplicationResponse::id)
            .contains(first, second).doesNotContain(pending);
        assertThat(result.content()).allMatch(
            application -> application.status() == ApplicationStatus.REJECTED
        );
    }

    @Test
    void shouldPaginateInDeterministicNewestFirstOrderEvenWhenTimestampsMatch() {
        Long first = createApplication("Older", "pagination-user", ApplicationStatus.PENDING);
        Long second = createApplication("Same time A", "pagination-user", ApplicationStatus.PENDING);
        Long third = createApplication("Same time B", "pagination-user", ApplicationStatus.PENDING);

        entityManager.flush();
        jdbcTemplate.update(
            "UPDATE investment_applications SET created_at = TIMESTAMPTZ '2026-01-01 10:00:00+00' WHERE id = ?",
            first
        );
        jdbcTemplate.update(
            "UPDATE investment_applications SET created_at = TIMESTAMPTZ '2026-01-01 11:00:00+00' WHERE id IN (?, ?)",
            second, third
        );
        entityManager.clear();

        var page0 = service.list("pagination-user", false, null, 0, 2);
        var page1 = service.list("pagination-user", false, null, 1, 2);

        assertThat(page0.content()).extracting(InvestmentApplicationResponse::id)
            .containsExactly(third, second);
        assertThat(page1.content()).extracting(InvestmentApplicationResponse::id)
            .containsExactly(first);
        assertThat(page0.totalElements()).isEqualTo(3);
        assertThat(page0.totalPages()).isEqualTo(2);
        assertThat(page0.page()).isZero();
        assertThat(page0.first()).isTrue();
        assertThat(page0.last()).isFalse();
        assertThat(page1.last()).isTrue();
    }

    @Test
    void shouldReturnEmptyPageForOwnerWithoutApplications() {
        createApplication("Other", "requester2", ApplicationStatus.PENDING);

        var result = service.list("no-applications", false, null, 0, 20);

        assertThat(result.content()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
    }

    @Test
    void shouldReturnApplicationAndItsOwnDecisionHistory() {
        Long id = createApplication("Main", "requester1", ApplicationStatus.PENDING);
        Long otherId = createApplication("Other", "requester1", ApplicationStatus.PENDING);

        approvalService.recordDecision(
            otherId, new DecisionRequest(DecisionType.APPROVE, "Other IA"), "approver3");
        approvalService.recordDecision(
            id, new DecisionRequest(DecisionType.APPROVE, "Approved"), "approver1");
        approvalService.recordDecision(
            id, new DecisionRequest(DecisionType.REJECT, "Not justified"), "approver2");

        entityManager.flush();
        entityManager.clear();

        var result = service.get(id, "requester1", false);

        assertThat(result.application().id()).isEqualTo(id);
        assertThat(result.application().status()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(result.application().category().name()).isEqualTo("Query Test IT");
        assertThat(result.application().costCenter().name()).isEqualTo("Hardware");
        assertThat(result.receivedApprovals()).isEqualTo(1);
        assertThat(result.decisions()).extracting(DecisionResponse::approver)
            .containsExactly("approver1", "approver2");
        assertThat(result.decisions()).extracting(DecisionResponse::decision)
            .containsExactly(DecisionType.APPROVE, DecisionType.REJECT);
        assertThat(result.decisions()).extracting(DecisionResponse::comment)
            .containsExactly("Approved", "Not justified");
    }

    @Test
    void shouldAllowApproverToReadAnyApplicationWithEmptyHistory() {
        Long id = createApplication("New", "requester2", ApplicationStatus.PENDING);

        var result = service.get(id, "approver1", true);

        assertThat(result.application().requester()).isEqualTo("requester2");
        assertThat(result.receivedApprovals()).isZero();
        assertThat(result.decisions()).isEmpty();
    }

    @Test
    void shouldHideApplicationsBelongingToAnotherRequester() {
        Long id = createApplication("Private", "requester2", ApplicationStatus.PENDING);

        assertThatThrownBy(() -> service.get(id, "requester1", false))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasMessage("Investment application not found: " + id);
    }

    @Test
    void shouldReturnNotFoundForUnknownApplication() {
        assertThatThrownBy(() -> service.get(Long.MAX_VALUE, "approver1", true))
            .isInstanceOf(ResourceNotFoundException.class);
    }

    @ParameterizedTest
    @CsvSource({"-1, 20", "0, 0", "0, 101", "2147483647, 100"})
    void shouldRejectInvalidPagination(int page, int size) {
        assertThatThrownBy(() -> service.list("requester1", false, null, page, size))
            .isInstanceOf(InvalidRequestException.class);
    }
}

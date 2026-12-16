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
import com.investment.approval.service.ApprovalService;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ApprovalConcurrencyTest extends AbstractRepositoryTest {

    @Autowired private InvestmentApplicationRepository applicationRepository;
    @Autowired private DecisionRepository decisionRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private CostCenterRepository costCenterRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbcTemplate;

    // The usual rollback-only test transaction cannot be shared with worker threads.
    // Commit fixtures and run each request in its own real PostgreSQL transaction.
    @ParameterizedTest
    @CsvSource({
        "1, false, 1, APPROVED",
        "2, false, 2, APPROVED",
        "2, true,  1, PENDING"
    })
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldSerializeConcurrentDecisions(
            int requiredApprovals, boolean sameApprover,
            int acceptedCount, ApplicationStatus expectedStatus) throws Exception {

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setTimeout(20);
        Fixture fixture = Objects.requireNonNull(tx.execute(status -> {
            Category category = categoryRepository.save(
                new Category("Concurrency " + UUID.randomUUID()));
            CostCenter center = costCenterRepository.save(new CostCenter(category, "Hardware"));
            InvestmentApplication application = applicationRepository.save(
                new InvestmentApplication(
                    center, "Concurrent decisions", "Test description",
                    BigDecimal.valueOf(1000L * requiredApprovals),
                    "EUR", "requester1", requiredApprovals
                ));
            return new Fixture(category.getId(), center.getId(), application.getId());
        }));

        ApprovalService service = new ApprovalService(applicationRepository, decisionRepository,
            new OutboxWriter(new OutboxRepository(jdbcTemplate), new ObjectMapper()));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            var first = executor.submit(() -> attempt(
                tx, service, fixture.applicationId(), "approver1", ready, start));
            var second = executor.submit(() -> attempt(
                tx, service, fixture.applicationId(),
                sameApprover ? "approver1" : "approver2", ready, start));

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Boolean> results = List.of(
                first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)
            );

            assertThat(results.stream().filter(Boolean::booleanValue).count())
                .isEqualTo(acceptedCount);

            tx.executeWithoutResult(status -> {
                var saved = applicationRepository.findById(fixture.applicationId()).orElseThrow();
                assertThat(saved.getStatus()).isEqualTo(expectedStatus);
                assertThat(decisionRepository.countByApplication_IdAndDecisionType(
                    fixture.applicationId(), DecisionType.APPROVE
                )).isEqualTo(acceptedCount);
                assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM outbox_events WHERE application_id = ?",
                    Long.class, fixture.applicationId()
                )).isEqualTo(expectedStatus == ApplicationStatus.PENDING ? 0L : 1L);
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
            if (!executor.awaitTermination(25, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Decision workers did not terminate");
            }

            // Committed fixtures must be removed explicitly (including outbox rows).
            tx.executeWithoutResult(status -> {
                jdbcTemplate.update("DELETE FROM outbox_events WHERE application_id = ?",
                    fixture.applicationId());
                jdbcTemplate.update("DELETE FROM decisions WHERE application_id = ?",
                    fixture.applicationId());
                applicationRepository.deleteById(fixture.applicationId());
                applicationRepository.flush();
                costCenterRepository.deleteById(fixture.costCenterId());
                costCenterRepository.flush();
                categoryRepository.deleteById(fixture.categoryId());
            });
        }
    }

    private boolean attempt(
            TransactionTemplate tx, ApprovalService service, Long id, String approver,
            CountDownLatch ready, CountDownLatch start) throws InterruptedException {

        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not start");
        }

        try {
            tx.executeWithoutResult(status ->
                service.recordDecision(id, new DecisionRequest(DecisionType.APPROVE, null), approver)
            );
            return true;
        } catch (DecisionConflictException expected) {
            // Expected conflicts are handled outside the transaction, after rollback.
            return false;
        }
    }

    private record Fixture(Long categoryId, Long costCenterId, Long applicationId) {
    }
}

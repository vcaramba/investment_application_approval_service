package com.investment.approval.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.investment.approval.domain.ApplicationStatus;
import com.investment.approval.domain.DecisionType;
import com.investment.approval.dto.DecisionRequest;
import com.investment.approval.event.outbox.OutboxDeliveryService;
import com.investment.approval.event.outbox.OutboxEvent;
import com.investment.approval.service.ApprovalService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest(properties = {
    "spring.datasource.password=test-only",
    "spring.rabbitmq.password=test-only",
    "spring.rabbitmq.dynamic=false",
    "management.health.rabbit.enabled=false",
    "app.outbox.enabled=false"
})
@Import(OutboxIntegrationTest.PostgresConfiguration.class)
class OutboxIntegrationTest {

    @Autowired private ApprovalService approvalService;
    @Autowired private OutboxDeliveryService deliveryService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ObjectMapper mapper;

    @MockitoBean private EventPublisher publisher;

    private final List<Long> applicationIds = new ArrayList<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresConfiguration {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> outboxPostgres() {
            return new PostgreSQLContainer<>("postgres:17.6");
        }
    }

    @AfterEach
    void cleanCommittedFixtures() {
        // Tests here use real commits, not a rollback-only outer test transaction.
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Long id : applicationIds) {
                jdbc.update("DELETE FROM outbox_events WHERE application_id = ?", id);
                jdbc.update("DELETE FROM decisions WHERE application_id = ?", id);
                jdbc.update("DELETE FROM investment_applications WHERE id = ?", id);
            }
        });
    }

    @Test
    void shouldCreateOneEventOnlyOnFinalApproval() throws Exception {
        long id = createApplication(2);
        var first = approvalService.recordDecision(id, approve(), "approver1");
        assertThat(first.status()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(eventCount(id)).isZero();

        var second = approvalService.recordDecision(id, approve(), "approver2");
        assertThat(second.status()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(status(id)).isEqualTo("APPROVED");
        assertThat(eventCount(id)).isEqualTo(1);
        assertThat(eventStatus(id)).isEqualTo("PENDING");

        var json = mapper.readTree(jdbc.queryForObject(
            "SELECT payload::text FROM outbox_events WHERE application_id = ?", String.class, id));
        assertThat(json.get("eventId").asText()).isEqualTo(eventId(id).toString());
        assertThat(json.get("eventType").asText()).isEqualTo(InvestmentApplicationFinalizedEvent.TYPE);
        assertThat(json.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(json.get("applicationId").asLong()).isEqualTo(id);
        assertThat(json.get("status").asText()).isEqualTo("APPROVED");
        assertThat(json.get("requester").asText()).isEqualTo("requester1");
        assertThat(json.get("requiredApprovals").asInt()).isEqualTo(2);
        assertThat(json.get("receivedApprovals").asLong()).isEqualTo(2);
        assertThat(json.get("occurredAt").asText()).isNotBlank();

        // The business request never contacts the broker.
        verifyNoInteractions(publisher);
    }

    @Test
    void shouldCreateFinalizationEventOnRejection() throws Exception {
        long id = createApplication(3);
        approvalService.recordDecision(id, approve(), "approver1");
        var rejected = approvalService.recordDecision(id,
            new DecisionRequest(DecisionType.REJECT, "Not justified"), "approver2");

        assertThat(rejected.status()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(eventCount(id)).isEqualTo(1);
        var json = mapper.readTree(jdbc.queryForObject(
            "SELECT payload::text FROM outbox_events WHERE application_id = ?", String.class, id));
        assertThat(json.get("status").asText()).isEqualTo("REJECTED");
        assertThat(json.get("receivedApprovals").asLong()).isEqualTo(1);
        verifyNoInteractions(publisher);
    }

    @Test
    void shouldRollbackDecisionStatusAndOutboxTogether() {
        long id = createApplication(1);

        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            approvalService.recordDecision(id, approve(), "approver1");
            assertThat(eventCount(id)).isEqualTo(1);
            transaction.setRollbackOnly();
        });

        assertThat(status(id)).isEqualTo("PENDING");
        assertThat(decisionCount(id)).isZero();
        assertThat(eventCount(id)).isZero();
        verifyNoInteractions(publisher);
    }

    @Test
    void shouldRollbackBusinessDecisionWhenOutboxInsertFails() {
        long id = createApplication(1);
        // Deliberately create a conflicting row to trigger the database uniqueness constraint.
        jdbc.update("""
            INSERT INTO outbox_events (id, application_id, event_type, payload, created_at)
            VALUES (?, ?, ?, '{}'::jsonb, CURRENT_TIMESTAMP)
            """, UUID.randomUUID(), id, InvestmentApplicationFinalizedEvent.TYPE);

        assertThatThrownBy(() -> approvalService.recordDecision(id, approve(), "approver1"))
            .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(status(id)).isEqualTo("PENDING");
        assertThat(decisionCount(id)).isZero();
        assertThat(eventCount(id)).isEqualTo(1); // only the original conflicting row
        verifyNoInteractions(publisher);
    }

    @Test
    void shouldMarkConfirmedEventSentAndNotPublishItAgain() {
        long id = createApplication(1);
        approvalService.recordDecision(id, approve(), "approver1");

        assertThat(deliveryService.deliverNext()).isEqualTo(OutboxDeliveryService.Result.SENT);
        assertThat(eventStatus(id)).isEqualTo("SENT");
        assertThat(jdbc.queryForObject("""
            SELECT published_at IS NOT NULL FROM outbox_events WHERE application_id = ?
            """, Boolean.class, id)).isTrue();
        assertThat(retryCount(id)).isZero();

        assertThat(deliveryService.deliverNext()).isEqualTo(OutboxDeliveryService.Result.EMPTY);
        verify(publisher, times(1)).publish(any(OutboxEvent.class));
    }

    @Test
    void shouldRetryFailedPublicationWithoutChangingBusinessStatusOrEventId() {
        long id = createApplication(1);
        approvalService.recordDecision(id, approve(), "approver1");
        UUID originalId = eventId(id);
        doThrow(new EventDeliveryException("Broker unavailable"))
            .doNothing().when(publisher).publish(any(OutboxEvent.class));

        assertThat(deliveryService.deliverNext()).isEqualTo(OutboxDeliveryService.Result.RETRY);
        assertThat(eventStatus(id)).isEqualTo("PENDING");
        assertThat(retryCount(id)).isEqualTo(1);
        assertThat(status(id)).isEqualTo("APPROVED");
        assertThat(jdbc.queryForObject("""
            SELECT published_at IS NULL AND next_attempt_at > CURRENT_TIMESTAMP
            FROM outbox_events WHERE application_id = ?
            """, Boolean.class, id)).isTrue();

        // A failed attempt is not retried until its backoff expires.
        assertThat(deliveryService.deliverNext()).isEqualTo(OutboxDeliveryService.Result.EMPTY);
        // Move time forward for the row without sleeping in the test.
        jdbc.update("""
            UPDATE outbox_events SET next_attempt_at = CURRENT_TIMESTAMP - INTERVAL '1 second'
            WHERE application_id = ?
            """, id);

        assertThat(deliveryService.deliverNext()).isEqualTo(OutboxDeliveryService.Result.SENT);
        assertThat(eventStatus(id)).isEqualTo("SENT");
        assertThat(retryCount(id)).isEqualTo(1);
        assertThat(eventId(id)).isEqualTo(originalId);

        ArgumentCaptor<OutboxEvent> attempts = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(publisher, times(2)).publish(attempts.capture());
        assertThat(attempts.getAllValues()).allSatisfy(event ->
            assertThat(event.id()).isEqualTo(originalId));
        assertThat(attempts.getAllValues().get(0).payload())
            .isEqualTo(attempts.getAllValues().get(1).payload());
    }

    @Test
    void shouldSkipRowAlreadyLockedByAnotherRelay() throws Exception {
        long id = createApplication(1);
        approvalService.recordDecision(id, approve(), "approver1");

        CountDownLatch publishing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            publishing.countDown();
            if (!release.await(15, TimeUnit.SECONDS)) {
                throw new EventDeliveryException("Test timed out waiting to release publisher");
            }
            return null;
        }).when(publisher).publish(any(OutboxEvent.class));

        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(deliveryService::deliverNext);
            assertThat(publishing.await(10, TimeUnit.SECONDS)).isTrue();

            var second = executor.submit(deliveryService::deliverNext);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(OutboxDeliveryService.Result.EMPTY);
            release.countDown();

            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(OutboxDeliveryService.Result.SENT);
            assertThat(eventStatus(id)).isEqualTo("SENT");
            verify(publisher, times(1)).publish(any(OutboxEvent.class));
        } finally {
            release.countDown();
            executor.shutdownNow();
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Relay test workers did not terminate");
            }
        }
    }

    private long createApplication(int requiredApprovals) {
        long id = jdbc.queryForObject("""
            INSERT INTO investment_applications
                (cost_center_id, title, description, amount, currency, requester,
                 status, required_approvals, created_at)
            VALUES ((SELECT cc.id FROM cost_centers cc JOIN categories c ON c.id = cc.category_id
                     WHERE c.name = 'IT' AND cc.name = 'Infrastructure'),
                    'Outbox test', 'Integration fixture', ?, 'EUR', 'requester1',
                    'PENDING', ?, CURRENT_TIMESTAMP)
            RETURNING id
            """, Long.class, BigDecimal.valueOf(1000L * requiredApprovals), requiredApprovals);
        applicationIds.add(id);
        return id;
    }

    private DecisionRequest approve() {
        return new DecisionRequest(DecisionType.APPROVE, null);
    }

    private long eventCount(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE application_id = ?",
            Long.class, id);
    }

    private long decisionCount(long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM decisions WHERE application_id = ?",
            Long.class, id);
    }

    private String status(long id) {
        return jdbc.queryForObject("SELECT status FROM investment_applications WHERE id = ?",
            String.class, id);
    }

    private String eventStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM outbox_events WHERE application_id = ?",
            String.class, id);
    }

    private UUID eventId(long id) {
        return jdbc.queryForObject("SELECT id FROM outbox_events WHERE application_id = ?",
            UUID.class, id);
    }

    private int retryCount(long id) {
        return jdbc.queryForObject("SELECT retry_count FROM outbox_events WHERE application_id = ?",
            Integer.class, id);
    }
}

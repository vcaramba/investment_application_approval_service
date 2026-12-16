package com.investment.approval.event;

import com.investment.approval.event.outbox.OutboxEvent;
import com.investment.approval.event.rabbitmq.RabbitMqConfig;
import com.investment.approval.event.rabbitmq.RabbitMqEventPublisher;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RabbitMqEventPublisherTest {

    // GenericContainer uses the existing Testcontainers core dependency.
    private static final GenericContainer<?> broker =
        new GenericContainer<>(DockerImageName.parse("rabbitmq:4.1.4-management"))
            .withEnv("RABBITMQ_DEFAULT_USER", "test-user")
            .withEnv("RABBITMQ_DEFAULT_PASS", "test-password")
            .withExposedPorts(5672)
            .waitingFor(Wait.forLogMessage(".*Server startup complete.*\\n", 1))
            .withStartupTimeout(Duration.ofMinutes(2));

    private static CachingConnectionFactory connectionFactory;
    private static RabbitTemplate template;
    private static RabbitAdmin admin;
    private static RabbitMqEventPublisher publisher;
    private static final RabbitMqConfig topology = new RabbitMqConfig();

    @BeforeAll
    static void startBroker() {
        broker.start();

        connectionFactory = new CachingConnectionFactory(broker.getHost(), broker.getMappedPort(5672));
        connectionFactory.setUsername("test-user");
        connectionFactory.setPassword("test-password");
        connectionFactory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        connectionFactory.setPublisherReturns(true);

        template = new RabbitTemplate(connectionFactory);
        template.setMandatory(true);
        admin = new RabbitAdmin(connectionFactory);
        publisher = new RabbitMqEventPublisher(template, 10_000);
    }

    @AfterAll
    static void stopBroker() {
        try {
            if (connectionFactory != null) {
                connectionFactory.destroy();
            }
        } finally {
            broker.stop();
        }
    }

    @BeforeEach
    void declareTopology() {
        var exchange = topology.investmentEventsExchange();
        var queue = topology.investmentNotificationsQueue();
        admin.declareExchange(exchange);
        admin.declareQueue(queue);
        admin.declareBinding(topology.investmentFinalizedBinding(exchange, queue));
        admin.purgeQueue(RabbitMqConfig.QUEUE, false);
    }

    @Test
    void shouldPublishPersistentJsonWithStableEventId() {
        OutboxEvent event = sampleEvent();

        // This call waits for a real publisher confirm from the Testcontainers broker.
        publisher.publish(event);

        var received = template.receive(RabbitMqConfig.QUEUE, 5_000);
        assertThat(received).isNotNull();
        assertThat(new String(received.getBody(), StandardCharsets.UTF_8)).isEqualTo(event.payload());
        assertThat(received.getMessageProperties().getMessageId()).isEqualTo(event.id().toString());
        assertThat(received.getMessageProperties().getType()).isEqualTo(event.eventType());
        assertThat(received.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(received.getMessageProperties().getReceivedDeliveryMode())
            .isEqualTo(MessageDeliveryMode.PERSISTENT);
    }

    @Test
    void shouldRejectUnroutablePublicationEvenWithPositiveBrokerConfirm() {
        admin.removeBinding(topology.investmentFinalizedBinding(
            topology.investmentEventsExchange(), topology.investmentNotificationsQueue()));

        assertThatThrownBy(() -> publisher.publish(sampleEvent()))
            .isInstanceOf(EventDeliveryException.class)
            .hasMessageContaining("unroutable");
        assertThat(template.receive(RabbitMqConfig.QUEUE, 100)).isNull();
    }

    private OutboxEvent sampleEvent() {
        UUID id = UUID.randomUUID();
        return new OutboxEvent(id, 42L, InvestmentApplicationFinalizedEvent.TYPE,
            """
            {"eventId":"%s","applicationId":42,"status":"APPROVED"}
            """.formatted(id), Instant.now(), 0);
    }
}

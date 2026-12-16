package com.investment.approval.event;

import com.investment.approval.event.outbox.OutboxEvent;
import com.investment.approval.event.rabbitmq.RabbitMqEventPublisher;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RabbitMqPublisherFailureTest {

    private RabbitTemplate template;
    private ConnectionFactory connectionFactory;

    @BeforeEach
    void setUp() {
        template = mock(RabbitTemplate.class);
        connectionFactory = mock(ConnectionFactory.class);
        when(template.getConnectionFactory()).thenReturn(connectionFactory);
        when(connectionFactory.isPublisherConfirms()).thenReturn(true);
        when(connectionFactory.isPublisherReturns()).thenReturn(true);
    }

    @Test
    void shouldFailOnNegativeConfirmation() {
        doAnswer(invocation -> {
            CorrelationData data = invocation.getArgument(3);
            data.getFuture().complete(new CorrelationData.Confirm(false, "test nack"));
            return null;
        }).when(template).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        var publisher = new RabbitMqEventPublisher(template, 1000);

        assertThatThrownBy(() -> publisher.publish(sampleEvent()))
            .isInstanceOf(EventDeliveryException.class)
            .hasMessageContaining("negatively acknowledged");
    }

    @Test
    void shouldFailOnConfirmationTimeout() {
        // The mocked template never completes the correlation future.
        var publisher = new RabbitMqEventPublisher(template, 25);

        assertThatThrownBy(() -> publisher.publish(sampleEvent()))
            .isInstanceOf(EventDeliveryException.class)
            .hasMessageContaining("could not be confirmed");
    }

    @Test
    void shouldFailSafelyWithoutPublisherReturns() {
        when(connectionFactory.isPublisherReturns()).thenReturn(false);
        var publisher = new RabbitMqEventPublisher(template, 1000);

        assertThatThrownBy(() -> publisher.publish(sampleEvent()))
            .isInstanceOf(EventDeliveryException.class)
            .hasMessageContaining("confirms and returns");
    }

    private OutboxEvent sampleEvent() {
        return new OutboxEvent(UUID.randomUUID(), 42L,
            InvestmentApplicationFinalizedEvent.TYPE, "{}", Instant.now(), 0);
    }
}

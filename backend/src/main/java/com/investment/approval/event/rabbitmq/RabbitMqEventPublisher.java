package com.investment.approval.event.rabbitmq;

import com.investment.approval.event.EventDeliveryException;
import com.investment.approval.event.EventPublisher;
import com.investment.approval.event.outbox.OutboxEvent;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RabbitMqEventPublisher implements EventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final long confirmTimeoutMs;

    public RabbitMqEventPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${app.outbox.confirm-timeout-ms:5000}") long confirmTimeoutMs) {
        if (confirmTimeoutMs <= 0) {
            throw new IllegalArgumentException("Publisher confirm timeout must be positive");
        }
        this.rabbitTemplate = rabbitTemplate;
        // Never allow an unroutable publication to be silently discarded.
        this.rabbitTemplate.setMandatory(true);
        this.confirmTimeoutMs = confirmTimeoutMs;
    }

    @Override
    public void publish(OutboxEvent event) {
        var connectionFactory = rabbitTemplate.getConnectionFactory();
        if (!connectionFactory.isPublisherConfirms() || !connectionFactory.isPublisherReturns()) {
            throw new EventDeliveryException("RabbitMQ correlated confirms and returns must be enabled");
        }
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        properties.setMessageId(event.id().toString());
        properties.setType(event.eventType());
        properties.setTimestamp(Date.from(event.createdAt()));

        Message message = new Message(event.payload().getBytes(StandardCharsets.UTF_8), properties);

        // A fresh correlation ID for each attempt, even if a previous confirm timed out.
        // The business event ID and messageId remain stable across retries for deduplication.
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());

        try {
            rabbitTemplate.send(RabbitMqConfig.EXCHANGE, RabbitMqConfig.ROUTING_KEY, message, correlation);

            var confirmation = correlation.getFuture().get(confirmTimeoutMs, TimeUnit.MILLISECONDS);
            if (!confirmation.isAck()) {
                throw new EventDeliveryException("RabbitMQ negatively acknowledged the publication");
            }
            // With correlated confirms and returns enabled, the return is populated before ack.
            if (correlation.getReturned() != null) {
                throw new EventDeliveryException("RabbitMQ returned an unroutable message");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new EventDeliveryException("Interrupted while awaiting RabbitMQ confirmation", e);
        } catch (AmqpException | ExecutionException | TimeoutException e) {
            throw new EventDeliveryException("RabbitMQ publication failed or could not be confirmed", e);
        }
    }
}

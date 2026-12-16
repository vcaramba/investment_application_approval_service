package com.investment.approval.event.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxScheduler {

    private static final int MAX_EVENTS_PER_POLL = 20;
    private final OutboxDeliveryService deliveryService;

    public OutboxScheduler(OutboxDeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:2000}")
    public void poll() {
        for (int i = 0; i < MAX_EVENTS_PER_POLL; i++) {
            // Stop on empty queue or failure; avoid hammering an unavailable broker.
            if (deliveryService.deliverNext() != OutboxDeliveryService.Result.SENT) {
                break;
            }
        }
    }
}

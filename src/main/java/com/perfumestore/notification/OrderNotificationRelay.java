package com.perfumestore.notification;

import com.perfumestore.dao.OrderPlacedEventRepository;
import com.perfumestore.entity.OrderPlacedEvent;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableFeignClients(clients = NotificationClient.class)
@ConditionalOnProperty(name = "notifications.relay.enabled", havingValue = "true")
class OrderNotificationRelay {
    private static final Logger log = LoggerFactory.getLogger(OrderNotificationRelay.class);

    private final OrderPlacedEventRepository outbox;
    private final NotificationClient client;

    OrderNotificationRelay(OrderPlacedEventRepository outbox, NotificationClient client) {
        this.outbox = outbox;
        this.client = client;
    }

    @Scheduled(fixedDelay = 5000)
    public void relayPendingEvents() {
        for (OrderPlacedEvent event : outbox.findReady(Instant.now(), PageRequest.of(0, 20))) {
            deliver(event);
        }
    }

    private void deliver(OrderPlacedEvent event) {
        var payload = new NotificationClient.OrderPlacedPayload(
                event.getId(), event.getOrderId(), event.getRecipientEmail(), event.getOccurredAt());
        try {
            int status = client.sendOrderPlaced(payload).getStatusCode().value();
            if (status == 201 || status == 204) {
                outbox.markDelivered(event.getId(), Instant.now());
                return;
            }

            log.warn("Notification service returned HTTP {} for event {}", status, event.getId());
        } catch (FeignException exception) {
            log.warn("Notification delivery failed for event {} (Feign status {})",
                    event.getId(), exception.status());
        }

        outbox.scheduleRetry(event.getId(), Instant.now().plusSeconds(30));
    }
}

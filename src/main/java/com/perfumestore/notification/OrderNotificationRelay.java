package com.perfumestore.notification;

import com.perfumestore.dao.OrderPlacedEventRepository;
import com.perfumestore.entity.OrderPlacedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "notifications.relay.enabled", havingValue = "true")
class OrderNotificationRelay {
    private static final Logger log = LoggerFactory.getLogger(OrderNotificationRelay.class);

    private final OrderPlacedEventRepository outbox;
    private final RestClient client;

    @Autowired
    OrderNotificationRelay(OrderPlacedEventRepository outbox) {
        this(outbox, createClient());
    }

    OrderNotificationRelay(OrderPlacedEventRepository outbox, RestClient client) {
        this.outbox = outbox;
        this.client = client;
    }

    private static RestClient createClient() {
        var requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build());
        requestFactory.setReadTimeout(Duration.ofSeconds(3));
        return RestClient.builder()
                .baseUrl("http://127.0.0.1:8081")
                .requestFactory(requestFactory)
                .build();
    }

    @Scheduled(fixedDelay = 5000)
    public void relayPendingEvents() {
        for (OrderPlacedEvent event : outbox.findReady(Instant.now(), PageRequest.of(0, 20))) {
            deliver(event);
        }
    }

    private void deliver(OrderPlacedEvent event) {
        var payload = new OrderPlacedPayload(
                event.getId(), event.getOrderId(), event.getRecipientEmail(), event.getOccurredAt());
        try {
            int status = client.post()
                    .uri("/internal/events/order-placed")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .exchange((request, response) -> response.getStatusCode().value());
            if (status == 201 || status == 204) {
                outbox.markDelivered(event.getId(), Instant.now());
                return;
            }

            log.warn("Notification service returned HTTP {} for event {}", status, event.getId());
        } catch (RestClientException exception) {
            log.warn("Notification delivery unavailable for event {}", event.getId());
        }

        outbox.scheduleRetry(event.getId(), Instant.now().plusSeconds(30));
    }

    private record OrderPlacedPayload(Long eventId, Long orderId, String recipientEmail, Instant occurredAt) {
    }
}

package com.perfumestore.notification;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.time.Instant;

@FeignClient(name = "notification-service")
public interface NotificationClient {
    @PostMapping("/internal/events/order-placed")
    ResponseEntity<Void> sendOrderPlaced(@RequestBody OrderPlacedPayload event);

    record OrderPlacedPayload(Long eventId, Long orderId, String recipientEmail, Instant occurredAt) {
    }
}

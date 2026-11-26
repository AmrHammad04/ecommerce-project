package com.perfumestore.notification;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@RestController
public class NotificationController {
    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);

    private final JdbcTemplate jdbc;

    public NotificationController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostMapping("/internal/events/order-placed")
    public ResponseEntity<Void> orderPlaced(@Valid @RequestBody OrderPlacedEvent event) {
        OffsetDateTime occurredAt = event.occurredAt().atOffset(ZoneOffset.UTC);
        try {
            jdbc.update("""
                    INSERT INTO simulated_confirmations (event_id, order_id, recipient_email, occurred_at)
                    VALUES (?, ?, ?, ?)
                    """, event.eventId(), event.orderId(), event.recipientEmail(), occurredAt);
        } catch (DuplicateKeyException duplicate) {
            Boolean sameEvent = jdbc.queryForObject("""
                    SELECT CASE WHEN COUNT(*) = 1 THEN TRUE ELSE FALSE END
                    FROM simulated_confirmations
                    WHERE event_id = ? AND order_id = ? AND recipient_email = ? AND occurred_at = ?
                    """, Boolean.class, event.eventId(), event.orderId(), event.recipientEmail(), occurredAt);
            if (!Boolean.TRUE.equals(sameEvent)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Event ID already has different details");
            }
            return ResponseEntity.noContent().build();
        }

        log.info("Recorded simulated confirmation for order {} (event {})", event.orderId(), event.eventId());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}

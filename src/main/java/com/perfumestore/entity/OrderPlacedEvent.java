package com.perfumestore.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "order_placed_outbox")
public class OrderPlacedEvent extends BaseEntity {

    @Column(name = "order_id", nullable = false, unique = true, updatable = false)
    private Long orderId;

    @Column(name = "recipient_email", nullable = false, updatable = false)
    private String recipientEmail;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    public Long getOrderId() {
        return orderId;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    protected OrderPlacedEvent() {
    }

    public OrderPlacedEvent(Order order) {
        this.orderId = order.getId();
        this.recipientEmail = order.getUser().getEmail();
        this.occurredAt = order.getCreatedAt();
    }
}

package com.perfumestore.notification;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record OrderPlacedEvent(
        @NotNull @Positive Long eventId,
        @NotNull @Positive Long orderId,
        @NotBlank @Email @Size(max = 255) String recipientEmail,
        @NotNull Instant occurredAt) {
}

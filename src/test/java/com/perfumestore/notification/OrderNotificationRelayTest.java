package com.perfumestore.notification;

import com.perfumestore.dao.OrderPlacedEventRepository;
import com.perfumestore.entity.OrderPlacedEvent;
import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderNotificationRelayTest {

    @Test
    void schedulesRetryAfterFailureAndMarksDeliveredAfterDuplicateAcknowledgment() {
        var outbox = mock(OrderPlacedEventRepository.class);
        var event = mock(OrderPlacedEvent.class);

        when(event.getId()).thenReturn(3L);
        when(event.getOrderId()).thenReturn(70L);
        when(event.getRecipientEmail()).thenReturn("customer@example.com");
        when(event.getOccurredAt()).thenReturn(Instant.parse("2026-11-26T09:00:00Z"));
        // Return the event on both polls to simulate it becoming eligible again.
        when(outbox.findReady(any(), any())).thenReturn(List.of(event));

        var client = mock(NotificationClient.class);
        when(client.sendOrderPlaced(any()))
                .thenThrow(mock(FeignException.ServiceUnavailable.class))
                .thenReturn(ResponseEntity.noContent().build());

        var relay = new OrderNotificationRelay(outbox, client);
        relay.relayPendingEvents();

        verify(outbox).scheduleRetry(eq(3L), any(Instant.class));
        verify(outbox, never()).markDelivered(any(), any());

        relay.relayPendingEvents();

        verify(outbox).markDelivered(eq(3L), any(Instant.class));
        verify(outbox).scheduleRetry(eq(3L), any(Instant.class));
    }
}

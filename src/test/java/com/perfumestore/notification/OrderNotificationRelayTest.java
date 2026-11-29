package com.perfumestore.notification;

import com.perfumestore.dao.OrderPlacedEventRepository;
import com.perfumestore.entity.OrderPlacedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class OrderNotificationRelayTest {

    @Test
    void schedulesRetryAfterFailureAndMarksDeliveredAfterSuccess() {
        var outbox = mock(OrderPlacedEventRepository.class);
        var event = mock(OrderPlacedEvent.class);

        when(event.getId()).thenReturn(3L);
        when(event.getOrderId()).thenReturn(70L);
        when(event.getRecipientEmail()).thenReturn("customer@example.com");
        when(event.getOccurredAt()).thenReturn(Instant.parse("2026-11-26T09:00:00Z"));
        // Return the event on both polls to simulate it becoming eligible again.
        when(outbox.findReady(any(), any())).thenReturn(List.of(event));

        String baseUrl = "http://127.0.0.1:8081";
        String eventUrl = baseUrl + "/internal/events/order-placed";
        var builder = RestClient.builder().baseUrl(baseUrl);
        var server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(eventUrl))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(eventUrl))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));

        var relay = new OrderNotificationRelay(outbox, builder.build());
        relay.relayPendingEvents();

        verify(outbox).scheduleRetry(eq(3L), any(Instant.class));
        verify(outbox, never()).markDelivered(any(), any());

        relay.relayPendingEvents();

        verify(outbox).markDelivered(eq(3L), any(Instant.class));
        verify(outbox).scheduleRetry(eq(3L), any(Instant.class));
        server.verify();
    }
}

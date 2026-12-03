package com.perfumestore.notification;

import com.perfumestore.dao.OrderPlacedEventRepository;
import com.perfumestore.dto.request.CartItemRequest;
import com.perfumestore.dto.request.CategoryRequest;
import com.perfumestore.dto.request.ProductRequest;
import com.perfumestore.dto.request.RegisterRequest;
import com.perfumestore.service.AccountService;
import com.perfumestore.service.CartService;
import com.perfumestore.service.CategoryService;
import com.perfumestore.service.OrderService;
import com.perfumestore.service.ProductService;
import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:perfume_outbox_recovery;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "notifications.relay.enabled=false",
        "eureka.client.enabled=false"
})
@ActiveProfiles("test")
class OrderNotificationRelayIntegrationTest {

    @Autowired private AccountService accounts;
    @Autowired private CartService carts;
    @Autowired private CategoryService categories;
    @Autowired private OrderService orders;
    @Autowired private ProductService products;
    @Autowired private OrderPlacedEventRepository outbox;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void checkoutEventIsPersistedAndDeliveredAfterNotificationServiceRecovers() {
        long buyerId = accounts.register(new RegisterRequest(
                "Buyer", "buyer@outbox.test", "OutboxTestPassword123!")).getId();
        long categoryId = categories.create(new CategoryRequest("Woody", "Woody notes")).getId();
        long productId = products.create(new ProductRequest(
                "Test Cedar", "Test House", "Test perfume", new BigDecimal("50.00"),
                1, 100, "Eau de Parfum", Set.of(categoryId))).getId();
        carts.add(buyerId, new CartItemRequest(productId, 1));

        var client = mock(NotificationClient.class);
        var unavailable = mock(FeignException.ServiceUnavailable.class);
        when(unavailable.status()).thenReturn(503);
        when(client.sendOrderPlaced(any()))
                .thenThrow(unavailable)
                .thenReturn(ResponseEntity.status(201).build());
        var relay = new OrderNotificationRelay(outbox, client);

        long orderId = orders.checkout(buyerId).getId();
        OutboxRow pending = rowFor(orderId);
        assertNull(pending.deliveredAt());
        assertNull(pending.nextAttemptAt());

        relay.relayPendingEvents();
        OutboxRow failed = rowFor(orderId);
        assertNull(failed.deliveredAt());
        assertNotNull(failed.nextAttemptAt());
        assertTrue(outbox.findReady(failed.nextAttemptAt().toInstant().minusSeconds(1),
                PageRequest.of(0, 1)).isEmpty());

        // Make the retry due without sleeping or changing the production delay.
        jdbc.update("UPDATE order_placed_outbox SET next_attempt_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(1)), pending.eventId());
        relay.relayPendingEvents();

        OutboxRow delivered = rowFor(orderId);
        assertEquals(pending.eventId(), delivered.eventId());
        assertNotNull(delivered.deliveredAt());
        assertNull(delivered.nextAttemptAt());

        relay.relayPendingEvents();
        var requests = ArgumentCaptor.forClass(NotificationClient.OrderPlacedPayload.class);
        verify(client, times(2)).sendOrderPlaced(requests.capture());
        var first = requests.getAllValues().get(0);
        assertEquals(pending.eventId(), first.eventId().longValue());
        assertEquals(orderId, first.orderId().longValue());
        assertEquals(first, requests.getAllValues().get(1));
    }

    private OutboxRow rowFor(long orderId) {
        return jdbc.queryForObject("""
                SELECT id, delivered_at, next_attempt_at
                FROM order_placed_outbox
                WHERE order_id = ?
                """, (row, index) -> new OutboxRow(row.getLong("id"),
                row.getTimestamp("delivered_at"), row.getTimestamp("next_attempt_at")), orderId);
    }

    private record OutboxRow(long eventId, Timestamp deliveredAt, Timestamp nextAttemptAt) {
    }
}

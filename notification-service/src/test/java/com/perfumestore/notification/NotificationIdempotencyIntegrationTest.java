package com.perfumestore.notification;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notification_idempotency_test",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.sql.init.mode=always",
        "eureka.client.enabled=false"
})
@AutoConfigureMockMvc
class NotificationIdempotencyIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void replayAcknowledgesTheOriginalEventWithoutCreatingAnotherConfirmation() throws Exception {
        String event = """
                {
                    "eventId": 42,
                    "orderId": 77,
                    "recipientEmail": "customer@example.test",
                    "occurredAt": "2026-12-03T07:57:16.064912Z"
                }
                """;

        submit(event).andExpect(status().isCreated());
        submit(event).andExpect(status().isNoContent());
        submit(event.replace("customer@example.test", "different@example.test"))
                .andExpect(status().isConflict());

        assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM simulated_confirmations", Long.class));
        assertEquals("customer@example.test", jdbc.queryForObject("""
                SELECT recipient_email FROM simulated_confirmations WHERE event_id = ? AND order_id = ?
                """, String.class, 42L, 77L));
    }

    private ResultActions submit(String event) throws Exception {
        return mvc.perform(post("/internal/events/order-placed")
                .contentType(MediaType.APPLICATION_JSON)
                .content(event));
    }
}

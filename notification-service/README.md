# Notification service

Run this local Spring Boot app from the store repository root with JDK 25.

```powershell
.\mvnw.cmd -f .\notification-service\pom.xml spring-boot:run
```

Send an OrderPlaced event to `POST http://127.0.0.1:8081/internal/events/order-placed`
with `Content-Type: application/json` and the JSON body below.

```json
{
  "eventId": 1,
  "orderId": 68,
  "recipientEmail": "seed.customer01@perfume.test",
  "occurredAt": "2026-11-26T08:32:50.882533Z"
}
```

Expect 201 on first delivery, 204 on identical replay, and 409 if the same ID
is reused with different details. The first delivery writes one simulated
confirmation to a local H2 file, which retains the event across restarts.
The app binds to loopback for local testing and logs only the order and event IDs.

This milestone uses manual replay from the store's outbox. It does not send
real email or automatically relay outbox rows.

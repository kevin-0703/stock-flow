package com.stockflow.kafka;

import com.stockflow.entity.EventRecord;
import com.stockflow.entity.EventType;
import java.time.Instant;
import java.util.UUID;

// The four event types share the same JSON envelope. The type and topic identify the outcome.
public record OrderEvent(UUID eventId, EventType eventType, Long orderId, String orderNumber,
                         Instant eventTimestamp, String reason) {
    static OrderEvent from(EventRecord record) {
        return new OrderEvent(record.getId(), record.getEventType(), record.getOrderId(),
                record.getOrderNumber(), record.getCreatedAt(), record.getErrorDescription());
    }
}

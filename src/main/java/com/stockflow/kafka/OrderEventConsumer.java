package com.stockflow.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.entity.EventType;
import com.stockflow.service.EventService;
import com.stockflow.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class OrderEventConsumer {
    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);
    private final ObjectMapper json;
    private final OrderService orders;
    private final EventService events;

    public OrderEventConsumer(ObjectMapper json, OrderService orders, EventService events) {
        this.json = json;
        this.orders = orders;
        this.events = events;
    }

    // Kafka commits the consumed offset after this listener returns successfully.
    @KafkaListener(topics = KafkaTopics.CREATED)
    public void handleCreated(String payload) throws JsonProcessingException {
        OrderEvent event = json.readValue(payload, OrderEvent.class);
        if (event.eventType() != EventType.ORDER_CREATED || event.eventId() == null || event.orderId() == null) {
            throw new IllegalArgumentException("Expected a valid ORDER_CREATED event");
        }
        orders.processCreated(event.eventId(), event.orderId());
        log.info("Handled order-created event {} for order {}", event.eventId(), event.orderId());
    }

    @KafkaListener(topics = KafkaTopics.DEAD_LETTER, id = "stockflow-dlt")
    public void handleDeadLetter(String payload) {
        OrderEvent event;
        try {
            event = json.readValue(payload, OrderEvent.class);
        } catch (JsonProcessingException exception) {
            log.error("Malformed order event retained on the dead-letter topic");
            return;
        }
        if (event != null && event.eventId() != null) {
            events.recordFailure(event.eventId());
            log.error("Dead-lettered order event {}", event.eventId());
        }
    }
}

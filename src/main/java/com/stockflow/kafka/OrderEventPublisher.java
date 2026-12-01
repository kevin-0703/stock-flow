package com.stockflow.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.entity.EventRecord;
import com.stockflow.entity.EventStatus;
import com.stockflow.repository.EventRecordRepository;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderEventPublisher {
    private final EventRecordRepository events;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;

    public OrderEventPublisher(EventRecordRepository events, KafkaTemplate<String, String> kafka, ObjectMapper json) {
        this.events = events;
        this.kafka = kafka;
        this.json = json;
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(UUID id) throws Exception {
        EventRecord event = events.lockById(id).orElseThrow();
        if (event.getStatus() != EventStatus.QUEUED) {
            return;
        }
        // KafkaTemplate sends to the broker. Wait for acknowledgement before marking the row published.
        kafka.send(KafkaTopics.forType(event.getEventType()), event.getOrderId().toString(),
                json.writeValueAsString(OrderEvent.from(event))).get(12, TimeUnit.SECONDS);
        event.changeStatus(EventStatus.PUBLISHED, event.getErrorDescription());
    }
}

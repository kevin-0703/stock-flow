package com.stockflow.kafka;

import com.stockflow.entity.EventStatus;
import com.stockflow.repository.EventRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
    private final EventRecordRepository events;
    private final OrderEventPublisher publisher;

    public OutboxDispatcher(EventRecordRepository events, OrderEventPublisher publisher) {
        this.events = events;
        this.publisher = publisher;
    }

    // Each publish has its own transaction, so one failed attempt never undoes earlier successes.
    @Scheduled(fixedDelayString = "${stockflow.outbox-delay-ms:1000}")
    public void sendQueuedEvents() {
        var batch = events.findByStatusOrderByCreatedAtAscIdAsc(EventStatus.QUEUED, PageRequest.of(0, 25));
        for (var event : batch) {
            try {
                publisher.publish(event.getId());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                log.warn("Kafka publish failed for event {}. The outbox will retry.", event.getId(), exception);
                return;
            }
        }
    }
}

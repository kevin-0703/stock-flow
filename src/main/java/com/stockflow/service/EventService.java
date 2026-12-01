package com.stockflow.service;

import com.stockflow.dto.ApiModels.EventResponse;
import com.stockflow.dto.ApiModels.PageResponse;
import com.stockflow.entity.*;
import com.stockflow.exception.ApiException;
import com.stockflow.mapper.ApiMapper;
import com.stockflow.repository.EventRecordRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EventService {
    private final EventRecordRepository events;

    public EventService(EventRecordRepository events) {
        this.events = events;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(EventType type, CustomerOrder order, String reason) {
        events.save(new EventRecord(UUID.randomUUID(), type, order.getId(), order.getOrderNumber(),
                EventStatus.QUEUED, reason, Instant.now()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public EventRecord lock(UUID id) {
        return events.lockById(id).orElseThrow(() -> ApiException.notFound("Event", id));
    }

    @Transactional
    public void recordFailure(UUID id) {
        events.lockById(id).filter(event -> event.getEventType() == EventType.ORDER_CREATED)
                .filter(event -> event.getStatus() != EventStatus.PROCESSED)
                .ifPresent(event -> event.changeStatus(EventStatus.FAILED, "Order processing exhausted its retries"));
    }

    public PageResponse<EventResponse> list(int page, int size) {
        return PageResponse.of(events.findAll(PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"))).map(ApiMapper::event));
    }

    public EventResponse get(UUID id) {
        return events.findById(id).map(ApiMapper::event).orElseThrow(() -> ApiException.notFound("Event", id));
    }
}

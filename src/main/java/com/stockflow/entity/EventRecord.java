package com.stockflow.entity;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import java.util.UUID;

@Entity
@Table(indexes = @Index(columnList = "status, created_at"))
public class EventRecord {
    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventType eventType;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private String orderNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EventStatus status;

    @Column(length = 500)
    private String errorDescription;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected EventRecord() {}

    public EventRecord(UUID id, EventType eventType, Long orderId, String orderNumber, EventStatus status, String errorDescription, Instant createdAt) {
        this.id = id;
        this.eventType = eventType;
        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.status = status;
        this.errorDescription = errorDescription;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public EventType getEventType() {
        return eventType;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public EventStatus getStatus() {
        return status;
    }

    public String getErrorDescription() {
        return errorDescription;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void changeStatus(EventStatus status, String errorDescription) {
        this.status = status;
        this.errorDescription = errorDescription;
    }
}

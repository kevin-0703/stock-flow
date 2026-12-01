package com.stockflow.kafka;

import com.stockflow.entity.EventType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class KafkaTopics {
    public static final String CREATED = "stockflow.order.created";
    public static final String CONFIRMED = "stockflow.order.confirmed";
    public static final String REJECTED = "stockflow.order.rejected";
    public static final String CANCELLED = "stockflow.order.cancelled";
    public static final String DEAD_LETTER = CREATED + ".DLT";

    @Bean
    KafkaAdmin.NewTopics orderTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(CREATED).partitions(1).replicas(1).build(),
                TopicBuilder.name(CONFIRMED).partitions(1).replicas(1).build(),
                TopicBuilder.name(REJECTED).partitions(1).replicas(1).build(),
                TopicBuilder.name(CANCELLED).partitions(1).replicas(1).build(),
                TopicBuilder.name(DEAD_LETTER).partitions(1).replicas(1).build());
    }

    static String forType(EventType type) {
        return switch (type) {
            case ORDER_CREATED -> CREATED;
            case ORDER_CONFIRMED -> CONFIRMED;
            case ORDER_REJECTED -> REJECTED;
            case ORDER_CANCELLED -> CANCELLED;
        };
    }
}

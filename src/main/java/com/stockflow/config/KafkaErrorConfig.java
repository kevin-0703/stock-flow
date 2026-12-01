package com.stockflow.config;

import com.stockflow.kafka.KafkaTopics;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaErrorConfig {
    @Bean
    DefaultErrorHandler orderErrorHandler(KafkaTemplate<String, String> kafka) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka, (record, error) -> {
            if (KafkaTopics.DEAD_LETTER.equals(record.topic())) {
                // Keep retrying database writes for the failure record without forwarding the DLT to itself.
                throw new IllegalStateException("Could not record dead-letter outcome", error);
            }
            return new TopicPartition(KafkaTopics.DEAD_LETTER, record.partition());
        });
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2L));
    }
}

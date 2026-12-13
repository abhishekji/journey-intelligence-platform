package com.acme.journey.common.config;

import com.acme.journey.ingestion.LiveIngestService;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.util.backoff.FixedBackOff;

/** Topics and failure handling for the real-time pipeline. */
@Configuration
public class LiveKafkaConfig {

    private static final int PARTITIONS = 3;

    @Bean
    KafkaAdmin.NewTopics liveTopics() {
        List<NewTopic> topics = List.of(LiveIngestService.JOURNEY_TOPIC, LiveIngestService.ELK_TOPIC,
                        LiveIngestService.ADOBE_TOPIC).stream()
                .flatMap(t -> java.util.stream.Stream.of(t, t + ".DLT"))
                .map(t -> TopicBuilder.name(t).partitions(PARTITIONS).replicas(1).build())
                .toList();
        return new KafkaAdmin.NewTopics(topics.toArray(NewTopic[]::new));
    }

    /**
     * ClickHouse outages are retried for ~40 s (the batch is re-delivered, not lost); after that the batch is
     * parked on the matching .DLT topic for replay.
     */
    @Bean
    DefaultErrorHandler liveErrorHandler(KafkaOperations<Object, Object> template) {
        return new DefaultErrorHandler(new DeadLetterPublishingRecoverer(template), new FixedBackOff(2000, 20));
    }
}

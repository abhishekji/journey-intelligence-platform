package com.acme.journey.ingestion;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/** Best-effort fan-out of journey events to Kafka; a broker outage must never fail an import. */
@Component
public class JourneyEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(JourneyEventPublisher.class);
    private static final String TOPIC = "journey-events";

    private final KafkaTemplate<String, JourneyEvent> kafka;
    private final boolean enabled;
    private final Counter published;
    private final Counter failed;

    public JourneyEventPublisher(KafkaTemplate<String, JourneyEvent> kafka, MeterRegistry registry,
                                 @Value("${app.kafka.publish-enabled:true}") boolean enabled) {
        this.kafka = kafka;
        this.enabled = enabled;
        this.published = Counter.builder("journey.kafka.publish").tag("outcome", "success").register(registry);
        this.failed = Counter.builder("journey.kafka.publish").tag("outcome", "failure").register(registry);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void publish(JourneyEvent event) {
        if (!enabled) {
            return;
        }
        try {
            kafka.send(TOPIC, event.journeyId(), event).whenComplete((result, ex) -> {
                if (ex == null) {
                    published.increment();
                } else {
                    failed.increment();
                    log.warn("Kafka publish failed for journey {}: {}", event.journeyId(), ex.getMessage());
                }
            });
        } catch (Exception ex) {
            failed.increment();
            log.warn("Kafka publish failed for journey {}: {}", event.journeyId(), ex.getMessage());
        }
    }
}

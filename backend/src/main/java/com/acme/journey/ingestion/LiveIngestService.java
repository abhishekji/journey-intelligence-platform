package com.acme.journey.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Entry point for the real-time path: validates records, then publishes them to Kafka and waits for the
 * broker acknowledgement, so an accepted record is durable even if the writer or ClickHouse is briefly down.
 */
@Service
public class LiveIngestService {

    public static final String JOURNEY_TOPIC = "rt.journey-events";
    public static final String ELK_TOPIC = "rt.elk-logs";
    public static final String ADOBE_TOPIC = "rt.adobe-metrics";
    static final int MAX_BATCH = 1000;
    private static final int MAX_SAMPLE_ERRORS = 5;
    private static final long ACK_TIMEOUT_SECONDS = 5;

    public enum Source {
        JOURNEYS("JOURNEY", JOURNEY_TOPIC), LOGS("ELK", ELK_TOPIC), ADOBE("ADOBE", ADOBE_TOPIC);

        final String label;
        final String topic;

        Source(String label, String topic) {
            this.label = label;
            this.topic = topic;
        }
    }

    public record LiveResult(String source, int accepted, int rejected, List<String> sampleErrors) {
    }

    private final KafkaTemplate<String, Object> kafka;
    private final MeterRegistry metrics;

    public LiveIngestService(KafkaTemplate<String, Object> kafka, MeterRegistry metrics) {
        this.kafka = kafka;
        this.metrics = metrics;
    }

    /** Accepts one JSON object or an array of up to {@value #MAX_BATCH} objects. */
    public LiveResult submit(Source source, JsonNode body) {
        if (body == null || body.isNull() || (body.isArray() && body.isEmpty())) {
            throw new IllegalArgumentException("Body must be a JSON object or a non-empty array of objects.");
        }
        List<JsonNode> items = new ArrayList<>();
        if (body.isArray()) {
            body.forEach(items::add);
        } else {
            items.add(body);
        }
        if (items.size() > MAX_BATCH) {
            throw new IllegalArgumentException("At most " + MAX_BATCH + " records per request.");
        }

        List<CompletableFuture<?>> acks = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int rejected = 0;
        for (int i = 0; i < items.size(); i++) {
            try {
                acks.add(send(source, items.get(i)));
            } catch (RuntimeException ex) {
                rejected++;
                if (errors.size() < MAX_SAMPLE_ERRORS) {
                    errors.add("record " + (i + 1) + ": " + ex.getMessage());
                }
            }
        }
        awaitAcks(acks);
        metrics.counter("journey.live.accepted", "source", source.label).increment(acks.size());
        metrics.counter("journey.live.rejected", "source", source.label).increment(rejected);
        return new LiveResult(source.label, acks.size(), rejected, List.copyOf(errors));
    }

    private CompletableFuture<?> send(Source source, JsonNode node) {
        if (!node.isObject()) {
            throw new IllegalArgumentException("each record must be a JSON object");
        }
        return switch (source) {
            case JOURNEYS -> {
                JourneyEvent e = LiveRecords.journeyFromJson(node);
                yield publish(source, e.journeyId(), e);
            }
            case LOGS -> {
                LiveRecords.ElkLog l = LiveRecords.ElkLog.fromJson(node);
                yield publish(source, l.service(), l);
            }
            case ADOBE -> {
                LiveRecords.AdobeRow a = LiveRecords.AdobeRow.fromJson(node);
                yield publish(source, a.reportSuite(), a);
            }
        };
    }

    private CompletableFuture<?> publish(Source source, String key, Object payload) {
        return kafka.send(source.topic, key, payload);
    }

    private void awaitAcks(List<CompletableFuture<?>> acks) {
        try {
            CompletableFuture.allOf(acks.toArray(CompletableFuture[]::new)).get(ACK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new LiveUnavailableException("Event broker did not acknowledge the records: " + ex.getMessage(), ex);
        }
    }

    /** Raised when records could not be made durable; maps to HTTP 503 so the producer retries. */
    public static class LiveUnavailableException extends RuntimeException {
        public LiveUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

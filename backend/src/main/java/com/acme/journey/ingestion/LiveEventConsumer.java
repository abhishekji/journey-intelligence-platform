package com.acme.journey.ingestion;

import com.acme.journey.common.event.RowsCommitted;
import com.acme.journey.correlation.RecordCorrelator;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Writes live records from Kafka to ClickHouse in micro-batches (one batch per poll, so latency stays
 * sub-second while ClickHouse still receives few, larger inserts). A failed insert is rethrown so the
 * container's error handler retries and finally dead-letters the batch; malformed payloads are skipped.
 */
@Component
public class LiveEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(LiveEventConsumer.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ApplicationEventPublisher events;
    private final MeterRegistry metrics;
    private final RecordCorrelator correlator;

    public LiveEventConsumer(JdbcTemplate jdbc, ObjectMapper mapper, ApplicationEventPublisher events,
                             MeterRegistry metrics, RecordCorrelator correlator) {
        this.correlator = correlator;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.events = events;
        this.metrics = metrics;
    }

    @KafkaListener(id = "live-journeys", topics = LiveIngestService.JOURNEY_TOPIC,
            autoStartup = "${app.live.consumer-enabled:true}")
    void journeys(List<String> payloads) {
        write("JOURNEY", JourneyIngester.SQL, payloads, JourneyEvent.class, correlator::journeys, JourneyEvent::toRow);
    }

    @KafkaListener(id = "live-logs", topics = LiveIngestService.ELK_TOPIC,
            autoStartup = "${app.live.consumer-enabled:true}")
    void logs(List<String> payloads) {
        write("ELK", ElkIngester.SQL, payloads, LiveRecords.ElkLog.class, correlator::logs,
                LiveRecords.ElkLog::toRow);
    }

    @KafkaListener(id = "live-adobe", topics = LiveIngestService.ADOBE_TOPIC,
            autoStartup = "${app.live.consumer-enabled:true}")
    void adobe(List<String> payloads) {
        write("ADOBE", AdobeIngester.SQL, payloads, LiveRecords.AdobeRow.class, correlator::adobe,
                LiveRecords.AdobeRow::toRow);
    }

    private <T> void write(String source, String sql, List<String> payloads, Class<T> type,
                           UnaryOperator<List<T>> enrich, Function<T, Object[]> toRow) {
        List<T> records = new ArrayList<>(payloads.size());
        for (String payload : payloads) {
            try {
                records.add(mapper.readValue(payload, type));
            } catch (Exception ex) {
                metrics.counter("journey.live.poison", "source", source).increment();
                log.warn("Skipping malformed {} record: {}", source, ex.getMessage());
            }
        }
        if (records.isEmpty()) {
            return;
        }
        List<Object[]> rows = enrich.apply(records).stream().map(toRow).toList();
        jdbc.batchUpdate(sql, rows);
        metrics.counter("journey.live.written", "source", source).increment(rows.size());
        events.publishEvent(RowsCommitted.of(source, rows.size()));
    }
}

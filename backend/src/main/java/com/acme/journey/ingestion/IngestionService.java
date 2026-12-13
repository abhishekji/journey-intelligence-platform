package com.acme.journey.ingestion;

import com.acme.journey.common.event.RowsCommitted;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final Map<String, BatchIngester<?>> ingesters;
    private final IngestionAuditRepository audit;
    private final MeterRegistry metrics;
    private final ApplicationEventPublisher events;

    public IngestionService(List<BatchIngester<?>> ingesters, IngestionAuditRepository audit, MeterRegistry metrics,
                            ApplicationEventPublisher events) {
        this.ingesters = ingesters.stream().collect(Collectors.toMap(BatchIngester::key, Function.identity()));
        this.audit = audit;
        this.metrics = metrics;
        this.events = events;
    }

    public IngestionResult ingest(String key, MultipartFile file) {
        BatchIngester<?> ingester = ingesters.get(key);
        if (ingester == null) {
            throw new IllegalArgumentException("Unknown source '%s'. Supported: %s".formatted(key, ingesters.keySet()));
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("The uploaded file is empty.");
        }

        UUID id = UUID.randomUUID();
        Instant started = Instant.now();
        Timer.Sample sample = Timer.start(metrics);
        log.info("Ingestion {} started: source={} file={} bytes={}", id, ingester.sourceName(),
                file.getOriginalFilename(), file.getSize());
        try (InputStream in = file.getInputStream()) {
            IngestionResult result = ingester.ingest(in);
            String status = result.rowsRejected() == 0 ? "SUCCESS" : "PARTIAL";
            finish(id, ingester, file, started, sample, result, status, String.join(" | ", result.sampleErrors()));
            return result;
        } catch (IngestionException ex) {
            finish(id, ingester, file, started, sample, ex.partial(), "FAILED", ex.getMessage());
            throw ex;
        } catch (IOException ex) {
            IngestionException wrapped = IngestionException.empty(ingester.sourceName(), ex);
            finish(id, ingester, file, started, sample, wrapped.partial(), "FAILED", ex.getMessage());
            throw wrapped;
        }
    }

    private void finish(UUID id, BatchIngester<?> ingester, MultipartFile file, Instant started, Timer.Sample sample,
                        IngestionResult result, String status, String details) {
        sample.stop(Timer.builder("journey.ingestion.duration").tag("source", ingester.sourceName())
                .tag("status", status).register(metrics));
        metrics.counter("journey.ingestion.rows", "source", ingester.sourceName(), "outcome", "written")
                .increment(result.rowsWritten());
        metrics.counter("journey.ingestion.rows", "source", ingester.sourceName(), "outcome", "rejected")
                .increment(result.rowsRejected());
        if (result.rowsWritten() > 0) {
            events.publishEvent(RowsCommitted.of(ingester.sourceName(), result.rowsWritten()));
        }
        log.info("Ingestion {} finished: status={} read={} written={} rejected={}", id, status,
                result.rowsRead(), result.rowsWritten(), result.rowsRejected());
        try {
            audit.record(id, result, String.valueOf(file.getOriginalFilename()), started, Instant.now(), status,
                    details == null ? "" : details);
        } catch (RuntimeException ex) {
            log.error("Could not write ingestion audit record {}", id, ex);
        }
    }

    public List<IngestionAuditRepository.AuditEntry> recentAudit(int limit) {
        return audit.recent(limit);
    }
}

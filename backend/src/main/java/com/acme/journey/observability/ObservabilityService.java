package com.acme.journey.observability;

import com.acme.journey.ingestion.JourneyEventPublisher;
import com.acme.journey.observability.ObservabilityModels.DependencyStatus;
import com.acme.journey.observability.ObservabilityModels.FailedJourney;
import com.acme.journey.observability.ObservabilityModels.JourneyTrace;
import com.acme.journey.observability.ObservabilityModels.LogEntry;
import com.acme.journey.observability.ObservabilityModels.SystemStatus;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ObservabilityService {

    private static final Set<String> LEVELS = Set.of("DEBUG", "INFO", "WARN", "ERROR", "FATAL");
    private static final int MAX_LIMIT = 500;

    private final ObservabilityRepository repository;
    private final JourneyEventPublisher publisher;
    private final String application;

    public ObservabilityService(ObservabilityRepository repository, JourneyEventPublisher publisher,
                                @Value("${spring.application.name}") String application) {
        this.repository = repository;
        this.publisher = publisher;
        this.application = application;
    }

    public SystemStatus status() {
        DependencyStatus clickhouse = checkClickHouse();
        Instant started = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        return new SystemStatus(application, started, Duration.between(started, Instant.now()).toSeconds(),
                List.of(clickhouse), publisher.isEnabled(), clickhouse.up() ? repository.tableStats() : List.of());
    }

    private DependencyStatus checkClickHouse() {
        long start = System.nanoTime();
        try {
            repository.ping();
            return new DependencyStatus("clickhouse", true, (System.nanoTime() - start) / 1_000_000, null);
        } catch (RuntimeException ex) {
            return new DependencyStatus("clickhouse", false, (System.nanoTime() - start) / 1_000_000, ex.getMessage());
        }
    }

    public List<LogEntry> searchLogs(String service, String level, String journeyId, String traceId, String requestId,
                                     String from, String to, int limit) {
        String normalizedLevel = level == null || level.isBlank() ? null : level.trim().toUpperCase();
        if (normalizedLevel != null && !LEVELS.contains(normalizedLevel)) {
            throw new IllegalArgumentException("level must be one of " + LEVELS);
        }
        return repository.searchLogs(service, normalizedLevel, journeyId, traceId, requestId, from, to,
                Math.max(1, Math.min(limit, MAX_LIMIT)));
    }

    public JourneyTrace trace(String journeyId) {
        if (journeyId == null || journeyId.isBlank()) {
            throw new IllegalArgumentException("journeyId is required.");
        }
        String id = journeyId.trim();
        return new JourneyTrace(id, repository.journeyEvents(id), repository.logsForJourney(id));
    }

    public List<FailedJourney> recentFailures(int limit) {
        return repository.recentFailures(Math.max(1, Math.min(limit, 100)));
    }
}

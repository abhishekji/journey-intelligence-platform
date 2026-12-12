package com.acme.journey.observability;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ObservabilityModels {

    private ObservabilityModels() {
    }

    public record TableStat(String table, long rows, Instant latest) {
    }

    public record DependencyStatus(String name, boolean up, long latencyMs, String error) {
    }

    public record SystemStatus(String application, Instant startedAt, long uptimeSeconds,
                               List<DependencyStatus> dependencies, boolean kafkaPublishEnabled,
                               List<TableStat> tables) {
    }

    public record LogEntry(String logId, Instant logTime, String journeyId, String traceId, String requestId,
                           String service, String level, String endpoint, String method, int statusCode,
                           long durationMs, String errorCode, String message) {
    }

    public record JourneyEventView(Instant eventTime, String eventType, String stepId, int stepSequence,
                                   String status, long durationMs, String errorCode, String traceId,
                                   String requestId, BigDecimal amount) {
    }

    public record JourneyTrace(String journeyId, List<JourneyEventView> events, List<LogEntry> logs) {
    }

    public record FailedJourney(String journeyId, String journeyType, Instant failedAt, String lastStep,
                                String errorCode) {
    }
}

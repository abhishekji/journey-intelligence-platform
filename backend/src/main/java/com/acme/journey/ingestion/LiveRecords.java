package com.acme.journey.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Validated, normalised shapes of live (streamed) records. The REST layer builds them from JSON using
 * the same snake_case field names as the CSV/JSONL imports; they travel through Kafka and are written
 * to ClickHouse by {@link LiveEventConsumer}.
 */
public final class LiveRecords {

    private static final int MAX_MESSAGE = 1000;

    private LiveRecords() {
    }

    public record ElkLog(UUID logId, Instant logTime, String journeyId, String traceId, String requestId,
                         String service, String environment, String level, String endpoint, String method,
                         int statusCode, int durationMs, String errorCode, String message,
                         String journeyType, String channel, String device, String correlationStatus) {

        static ElkLog fromJson(JsonNode n) {
            String message = text(n, "message", "");
            return new ElkLog(UUID.fromString(text(n, "log_id", UUID.randomUUID().toString())),
                    Instant.parse(text(n, "log_time", Instant.now().toString())),
                    text(n, "journey_id", ""), text(n, "trace_id", ""), text(n, "request_id", ""),
                    text(n, "service", "unknown"), text(n, "environment", "local"), text(n, "level", "INFO"),
                    text(n, "endpoint", ""), text(n, "method", "GET"),
                    Integer.parseInt(text(n, "status_code", "200")), Integer.parseInt(text(n, "duration_ms", "0")),
                    text(n, "error_code", ""), message.substring(0, Math.min(MAX_MESSAGE, message.length())),
                    "", "", "", "NONE");
        }

        Object[] toRow() {
            return new Object[]{logId, java.sql.Timestamp.from(logTime), journeyId, traceId, requestId, service,
                    environment, level, endpoint, method, statusCode, durationMs, errorCode, message,
                    nz(journeyType), nz(channel), nz(device), correlationStatus == null ? "NONE" : correlationStatus};
        }
    }

    /** Adobe rows are additive intraday deltas for the report date; queries sum them. */
    public record AdobeRow(LocalDate reportDate, String reportSuite, String journeyType, String channel,
                           String device, long visits, long uniqueVisitors, long journeyStarts, long completions,
                           long orders, BigDecimal revenue, String sourceRowId) {

        static AdobeRow fromJson(JsonNode n) {
            return new AdobeRow(AdobeIngester.parseDate(text(n, "report_date", LocalDate.now().toString())),
                    required(n, "report_suite"), required(n, "journey_type"), text(n, "channel", "DIRECT"),
                    text(n, "device", "WEB"), Long.parseLong(text(n, "visits", "0")),
                    Long.parseLong(text(n, "unique_visitors", "0")), Long.parseLong(text(n, "journey_starts", "0")),
                    Long.parseLong(text(n, "completions", "0")), Long.parseLong(text(n, "orders", "0")),
                    new BigDecimal(text(n, "revenue", "0")), text(n, "source_row_id", UUID.randomUUID().toString()));
        }

        Object[] toRow() {
            return new Object[]{java.sql.Date.valueOf(reportDate), reportSuite, journeyType, channel, device, visits,
                    uniqueVisitors, journeyStarts, completions, orders, revenue, sourceRowId};
        }
    }

    static JourneyEvent journeyFromJson(JsonNode n) {
        return new JourneyEvent(UUID.fromString(text(n, "event_id", UUID.randomUUID().toString())),
                required(n, "journey_id"), text(n, "customer_ref", ""), text(n, "session_id", ""),
                text(n, "journey_type", "APPLICATION"), text(n, "event_type", "STEP_STARTED"),
                text(n, "step_id", "UNKNOWN"), Integer.parseInt(text(n, "step_sequence", "0")),
                Instant.parse(text(n, "event_time", Instant.now().toString())), text(n, "channel", "DIRECT"),
                text(n, "device", "WEB"), text(n, "status", "SUCCESS"), text(n, "trace_id", ""),
                text(n, "request_id", ""), new BigDecimal(text(n, "amount", "0")), text(n, "currency", "INR"),
                Long.parseLong(text(n, "file_size_bytes", "0")), Integer.parseInt(text(n, "duration_ms", "0")),
                text(n, "error_code", ""), "JOURNEY");
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }

    private static String required(JsonNode n, String key) {
        String v = text(n, key, "");
        if (v.isBlank()) {
            throw new IllegalArgumentException("missing required field " + key);
        }
        return v;
    }

    private static String text(JsonNode n, String key, String fallback) {
        JsonNode v = n.get(key);
        return v == null || v.isNull() || v.asText().isBlank() ? fallback : v.asText().trim();
    }
}

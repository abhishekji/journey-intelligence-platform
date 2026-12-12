package com.acme.journey.ingestion;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record JourneyEvent(UUID eventId, String journeyId, String customerRef, String sessionId,
                           String journeyType, String eventType, String stepId, int stepSequence, Instant eventTime,
                           String channel, String device, String status, String traceId, String requestId,
                           BigDecimal amount, String currency, long fileSizeBytes, int durationMs,
                           String errorCode, String source) {

    Object[] toRow() {
        return new Object[]{eventId, journeyId, customerRef, sessionId, journeyType, eventType, stepId, stepSequence,
                java.sql.Timestamp.from(eventTime), channel, device, status, traceId, requestId, amount, currency,
                fileSizeBytes, durationMs, errorCode, source};
    }
}

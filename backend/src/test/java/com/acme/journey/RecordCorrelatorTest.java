package com.acme.journey;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.acme.journey.correlation.Dimensions;
import com.acme.journey.correlation.RecordCorrelator;
import com.acme.journey.ingestion.JourneyEvent;
import com.acme.journey.ingestion.LiveRecords.AdobeRow;
import com.acme.journey.ingestion.LiveRecords.ElkLog;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

class RecordCorrelatorTest {

    private final RecordCorrelator correlator =
            new RecordCorrelator(Mockito.mock(JdbcTemplate.class), new SimpleMeterRegistry());

    private static JourneyEvent journey(String id, String type, String trace, String request) {
        return new JourneyEvent(UUID.randomUUID(), id, "", "", type, "journey started", "S", 1, Instant.now(),
                "paid search", "Mobile", "success", trace, request, BigDecimal.ZERO, "INR", 0, 0, "", "JOURNEY");
    }

    private static ElkLog log(String journeyId, String trace, String request) {
        return new ElkLog(UUID.randomUUID(), Instant.now(), journeyId, trace, request, "gateway", "local", "ERROR",
                "/x", "GET", 500, 10, "E", "m", "", "", "", "NONE");
    }

    @Test
    void canonicalisesDimensions() {
        assertEquals("LOAN_APPLICATION", Dimensions.canonical(" loan-application ", "X"));
        assertEquals("X", Dimensions.canonical("  ", "X"));
    }

    @Test
    void logsInheritJourneyDimensionsViaJourneyTraceAndRequest() {
        correlator.journeys(List.of(journey("J-1", "Loan Application", "T-1", "R-1")));

        List<ElkLog> out = correlator.logs(List.of(log("J-1", "", ""), log("", "T-1", ""), log("", "", "R-1"),
                log("", "T-9", "R-9")));

        assertEquals(List.of("DIRECT", "TRACE", "REQUEST", "NONE"),
                out.stream().map(ElkLog::correlationStatus).toList());
        assertEquals("J-1", out.get(1).journeyId());
        assertEquals("J-1", out.get(2).journeyId());
        assertEquals("LOAN_APPLICATION", out.get(1).journeyType());
        assertEquals("PAID_SEARCH", out.get(2).channel());
        assertEquals("", out.get(3).journeyId());
    }

    @Test
    void journeyEventMissingTraceIsFilledFromLogWithSameRequest() {
        correlator.logs(List.of(log("J-2", "T-2", "R-2")));

        JourneyEvent out = correlator.journeys(List.of(journey("J-2", "card", "", "R-2"))).get(0);

        assertEquals("T-2", out.traceId());
        assertEquals("JOURNEY_STARTED", out.eventType());
        assertEquals("SUCCESS", out.status());
    }

    @Test
    void adobeRowsGetTheSameCanonicalDimensions() {
        AdobeRow row = new AdobeRow(LocalDate.now(), "suite", "Loan Application", "paid-search", "mobile", 1, 1, 1, 1,
                1, BigDecimal.ONE, "A-1");

        AdobeRow out = correlator.adobe(List.of(row)).get(0);

        assertEquals("LOAN_APPLICATION", out.journeyType());
        assertEquals("PAID_SEARCH", out.channel());
        assertEquals("MOBILE", out.device());
    }
}

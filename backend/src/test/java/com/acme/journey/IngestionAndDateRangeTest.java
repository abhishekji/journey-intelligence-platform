package com.acme.journey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.acme.journey.common.web.DateRange;
import com.acme.journey.correlation.RecordCorrelator;
import com.acme.journey.ingestion.AdobeIngester;
import com.acme.journey.ingestion.IngestionResult;
import com.acme.journey.ingestion.JourneyEventPublisher;
import com.acme.journey.ingestion.JourneyIngester;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class IngestionAndDateRangeTest {

    private static ByteArrayInputStream stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void dateRangeRejectsInvertedRange() {
        assertThrows(IllegalArgumentException.class,
                () -> new DateRange(LocalDate.parse("2026-02-01"), LocalDate.parse("2026-01-01")));
    }

    @Test
    void journeyIngesterCountsRejectedRowsAndKeepsReasons() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        JourneyEventPublisher publisher = mock(JourneyEventPublisher.class);
        String csv = "journey_id,event_type,event_time,step_sequence\n"
                + "JRN-1,STEP_STARTED,2026-01-01T00:00:00Z,1\n"
                + ",STEP_STARTED,2026-01-01T00:00:00Z,1\n"
                + "JRN-3,STEP_STARTED,not-a-time,1\n";

        IngestionResult result = new JourneyIngester(jdbc, publisher, new RecordCorrelator(jdbc, new SimpleMeterRegistry())).ingest(stream(csv));

        assertEquals(3, result.rowsRead());
        assertEquals(1, result.rowsWritten());
        assertEquals(2, result.rowsRejected());
        assertEquals(2, result.sampleErrors().size());
        verify(jdbc).batchUpdate(anyString(), anyList());
    }

    @Test
    void adobeIngesterAcceptsDayFirstDates() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        String csv = "report_date,report_suite,journey_type,channel,device,visits,unique_visitors,journey_starts,"
                + "completions,orders,revenue,source_row_id\n"
                + "01-10-2025,demo,LOAN_APPLICATION,WEB,MOBILE,10,8,5,3,2,100.50,A-1\n";

        IngestionResult result = new AdobeIngester(jdbc, new RecordCorrelator(jdbc, new SimpleMeterRegistry())).ingest(stream(csv));

        assertEquals(1, result.rowsWritten());
        assertEquals(0, result.rowsRejected());
    }
}

package com.acme.journey.ingestion;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.List;
import java.util.UUID;
import com.acme.journey.correlation.RecordCorrelator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JourneyIngester extends BatchIngester<JourneyEvent> {

    static final String SQL = "INSERT INTO journey.journey_events (event_id,journey_id,customer_ref,session_id,"
            + "journey_type,event_type,step_id,step_sequence,event_time,channel,device,status,trace_id,request_id,amount,"
            + "currency,file_size_bytes,duration_ms,error_code,source) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";

    private final JourneyEventPublisher publisher;
    private final RecordCorrelator correlator;

    public JourneyIngester(JdbcTemplate jdbc, JourneyEventPublisher publisher, RecordCorrelator correlator) {
        super(jdbc);
        this.publisher = publisher;
        this.correlator = correlator;
    }

    @Override
    public String key() {
        return "journeys";
    }

    @Override
    public String sourceName() {
        return "JOURNEY";
    }

    @Override
    protected String insertSql() {
        return SQL;
    }

    @Override
    protected void read(InputStream in, RowSink<JourneyEvent> sink) throws IOException {
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build().parse(reader)) {
            for (CSVRecord r : parser) {
                JourneyEvent event;
                try {
                    event = parse(r);
                } catch (Exception ex) {
                    sink.reject(ex.getMessage());
                    continue;
                }
                sink.accept(event);
            }
        }
    }

    @Override
    protected Object[] toRow(JourneyEvent event) {
        return event.toRow();
    }

    @Override
    protected List<JourneyEvent> enrich(List<JourneyEvent> batch) {
        return correlator.journeys(batch);
    }

    @Override
    protected void written(List<JourneyEvent> batch) {
        batch.forEach(publisher::publish);
    }

    static JourneyEvent parse(CSVRecord r) {
        return new JourneyEvent(
                UUID.fromString(value(r, "event_id", UUID.randomUUID().toString())),
                required(r, "journey_id"), value(r, "customer_ref", ""), value(r, "session_id", ""),
                value(r, "journey_type", "APPLICATION"), value(r, "event_type", "STEP_STARTED"),
                value(r, "step_id", "UNKNOWN"), Integer.parseInt(value(r, "step_sequence", "0")),
                Instant.parse(value(r, "event_time", Instant.now().toString())),
                value(r, "channel", "DIRECT"), value(r, "device", "WEB"), value(r, "status", "SUCCESS"),
                value(r, "trace_id", ""), value(r, "request_id", ""), new BigDecimal(value(r, "amount", "0")),
                value(r, "currency", "INR"), Long.parseLong(value(r, "file_size_bytes", "0")),
                Integer.parseInt(value(r, "duration_ms", "0")), value(r, "error_code", ""), "JOURNEY");
    }

    private static String required(CSVRecord r, String key) {
        String v = value(r, key, "");
        if (v.isEmpty()) {
            throw new IllegalArgumentException("missing required field " + key);
        }
        return v;
    }

    static String value(CSVRecord r, String key, String fallback) {
        if (!r.isMapped(key) || !r.isSet(key)) {
            return fallback;
        }
        String v = r.get(key);
        return v == null || v.isBlank() ? fallback : v.trim();
    }
}

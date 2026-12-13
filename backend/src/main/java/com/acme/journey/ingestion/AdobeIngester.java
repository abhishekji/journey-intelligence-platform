package com.acme.journey.ingestion;

import com.acme.journey.correlation.RecordCorrelator;
import com.acme.journey.ingestion.LiveRecords.AdobeRow;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.List;
import com.acme.journey.correlation.RecordCorrelator;
import com.acme.journey.ingestion.LiveRecords.AdobeRow;
import java.time.format.DateTimeFormatter;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AdobeIngester extends BatchIngester<AdobeRow> {

    static final String SQL = "INSERT INTO journey.adobe_daily (report_date,report_suite,journey_type,channel,"
            + "device,visits,unique_visitors,journey_starts,completions,orders,revenue,source_row_id) "
            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?)";
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private final RecordCorrelator correlator;

    public AdobeIngester(JdbcTemplate jdbc, RecordCorrelator correlator) {
        super(jdbc);
        this.correlator = correlator;
    }

    @Override
    public String key() {
        return "adobe";
    }

    @Override
    public String sourceName() {
        return "ADOBE";
    }

    @Override
    protected String insertSql() {
        return SQL;
    }

    @Override
    protected void read(InputStream in, RowSink<AdobeRow> sink) throws IOException {
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).build().parse(reader)) {
            for (CSVRecord r : parser) {
                try {
                    sink.accept(parse(r));
                } catch (Exception ex) {
                    sink.reject(ex.getMessage());
                }
            }
        }
    }

    @Override
    protected Object[] toRow(AdobeRow row) {
        return row.toRow();
    }

    @Override
    protected List<AdobeRow> enrich(List<AdobeRow> batch) {
        return correlator.adobe(batch);
    }

    static AdobeRow parse(CSVRecord r) {
        return new AdobeRow(parseDate(r.get("report_date")), r.get("report_suite"), r.get("journey_type"),
                r.get("channel"), r.get("device"), Long.parseLong(r.get("visits")),
                Long.parseLong(r.get("unique_visitors")), Long.parseLong(r.get("journey_starts")),
                Long.parseLong(r.get("completions")), Long.parseLong(r.get("orders")),
                new BigDecimal(r.get("revenue")), r.get("source_row_id"));
    }

    // The sample export uses dd-MM-yyyy; ISO dates are accepted too.
    static LocalDate parseDate(String raw) {
        String v = raw.trim();
        return v.matches("\\d{2}-\\d{2}-\\d{4}") ? LocalDate.parse(v, DMY) : LocalDate.parse(v);
    }
}

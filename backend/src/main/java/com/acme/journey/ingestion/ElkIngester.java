package com.acme.journey.ingestion;

import com.acme.journey.correlation.RecordCorrelator;
import com.acme.journey.ingestion.LiveRecords.ElkLog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ElkIngester extends BatchIngester<ElkLog> {

    static final String SQL = "INSERT INTO journey.elk_logs (log_id,log_time,journey_id,trace_id,request_id,"
            + "service,environment,level,endpoint,method,status_code,duration_ms,error_code,message,"
            + "journey_type,channel,device,correlation_status) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
    private final ObjectMapper mapper;
    private final RecordCorrelator correlator;

    public ElkIngester(JdbcTemplate jdbc, ObjectMapper mapper, RecordCorrelator correlator) {
        super(jdbc);
        this.mapper = mapper;
        this.correlator = correlator;
    }

    @Override
    public String key() {
        return "elk";
    }

    @Override
    public String sourceName() {
        return "ELK";
    }

    @Override
    protected String insertSql() {
        return SQL;
    }

    @Override
    protected void read(InputStream in, RowSink<ElkLog> sink) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                try {
                    JsonNode node = mapper.readTree(line);
                    sink.accept(ElkLog.fromJson(node));
                } catch (Exception ex) {
                    sink.reject(ex.getMessage());
                }
            }
        }
    }

    @Override
    protected Object[] toRow(ElkLog log) {
        return log.toRow();
    }

    @Override
    protected List<ElkLog> enrich(List<ElkLog> batch) {
        return correlator.logs(batch);
    }
}

package com.acme.journey.ingestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ElkIngester extends BatchIngester {

    private static final String SQL = "INSERT INTO journey.elk_logs (log_id,log_time,journey_id,trace_id,request_id,"
            + "service,environment,level,endpoint,method,status_code,duration_ms,error_code,message) "
            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
    private static final int MAX_MESSAGE = 1000;

    private final ObjectMapper mapper;

    public ElkIngester(JdbcTemplate jdbc, ObjectMapper mapper) {
        super(jdbc);
        this.mapper = mapper;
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
    protected void read(InputStream in, RowSink sink) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                try {
                    sink.accept(toRow(mapper.readTree(line)));
                } catch (Exception ex) {
                    sink.reject(ex.getMessage());
                }
            }
        }
    }

    static Object[] toRow(JsonNode n) {
        String message = text(n, "message", "");
        return new Object[]{UUID.fromString(text(n, "log_id", UUID.randomUUID().toString())),
                java.sql.Timestamp.from(Instant.parse(text(n, "log_time", Instant.now().toString()))),
                text(n, "journey_id", ""), text(n, "trace_id", ""), text(n, "request_id", ""),
                text(n, "service", "unknown"), text(n, "environment", "local"), text(n, "level", "INFO"),
                text(n, "endpoint", ""), text(n, "method", "GET"), Integer.parseInt(text(n, "status_code", "200")),
                Integer.parseInt(text(n, "duration_ms", "0")), text(n, "error_code", ""),
                message.substring(0, Math.min(MAX_MESSAGE, message.length()))};
    }

    private static String text(JsonNode n, String key, String fallback) {
        JsonNode v = n.get(key);
        return v == null || v.isNull() ? fallback : v.asText();
    }
}

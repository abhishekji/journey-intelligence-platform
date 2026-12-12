package com.acme.journey.observability;

import com.acme.journey.observability.ObservabilityModels.FailedJourney;
import com.acme.journey.observability.ObservabilityModels.JourneyEventView;
import com.acme.journey.observability.ObservabilityModels.LogEntry;
import com.acme.journey.observability.ObservabilityModels.TableStat;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class ObservabilityRepository {

    // Table and time column names are fixed constants, never user input.
    private static final Map<String, String> TABLE_TIME_COLUMN = Map.of(
            "journey_events", "event_time",
            "adobe_daily", "report_date",
            "elk_logs", "log_time",
            "ingestion_audit", "started_at");

    private static final String LOG_COLUMNS = "toString(log_id) id,log_time,journey_id,trace_id,request_id,service,"
            + "level,endpoint,method,status_code,duration_ms,error_code,message";

    private static final RowMapper<LogEntry> LOG_MAPPER = (rs, i) -> new LogEntry(rs.getString("id"),
            rs.getTimestamp("log_time").toInstant(), rs.getString("journey_id"), rs.getString("trace_id"),
            rs.getString("request_id"), rs.getString("service"), rs.getString("level"), rs.getString("endpoint"),
            rs.getString("method"), rs.getInt("status_code"), rs.getLong("duration_ms"), rs.getString("error_code"),
            rs.getString("message"));

    private final JdbcTemplate jdbc;

    public ObservabilityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void ping() {
        jdbc.queryForObject("SELECT 1", Integer.class);
    }

    public List<TableStat> tableStats() {
        List<TableStat> stats = new ArrayList<>();
        new java.util.TreeMap<>(TABLE_TIME_COLUMN).forEach((table, column) -> stats.add(jdbc.queryForObject(
                "SELECT count() cnt, max(" + column + ") latest FROM journey." + table,
                (rs, i) -> new TableStat(table, rs.getLong("cnt"), latest(rs)))));
        return stats;
    }

    private static Instant latest(ResultSet rs) throws SQLException {
        if (rs.getLong("cnt") == 0) {
            return null;
        }
        java.sql.Timestamp ts = rs.getTimestamp("latest");
        return ts == null ? null : ts.toInstant();
    }

    public List<LogEntry> searchLogs(String service, String level, String journeyId, String traceId, String requestId,
                                     String from, String to, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + LOG_COLUMNS + " FROM journey.elk_logs WHERE 1=1");
        List<Object> args = new ArrayList<>();
        append(sql, args, "service = ?", service);
        append(sql, args, "level = ?", level);
        append(sql, args, "journey_id = ?", journeyId);
        append(sql, args, "trace_id = ?", traceId);
        append(sql, args, "request_id = ?", requestId);
        append(sql, args, "toDate(log_time) >= toDate(?)", from);
        append(sql, args, "toDate(log_time) <= toDate(?)", to);
        sql.append(" ORDER BY log_time DESC LIMIT ").append(limit);
        return jdbc.query(sql.toString(), LOG_MAPPER, args.toArray());
    }

    private static void append(StringBuilder sql, List<Object> args, String clause, String value) {
        if (value != null && !value.isBlank()) {
            sql.append(" AND ").append(clause);
            args.add(value.trim());
        }
    }

    public List<JourneyEventView> journeyEvents(String journeyId) {
        return jdbc.query("SELECT event_time,event_type,step_id,step_sequence,status,duration_ms,error_code,trace_id,"
                        + "request_id,amount FROM journey.journey_events WHERE journey_id = ? "
                        + "ORDER BY event_time, step_sequence LIMIT 500",
                (rs, i) -> new JourneyEventView(rs.getTimestamp("event_time").toInstant(), rs.getString("event_type"),
                        rs.getString("step_id"), rs.getInt("step_sequence"), rs.getString("status"),
                        rs.getLong("duration_ms"), rs.getString("error_code"), rs.getString("trace_id"),
                        rs.getString("request_id"), rs.getBigDecimal("amount")),
                journeyId);
    }

    public List<LogEntry> logsForJourney(String journeyId) {
        return jdbc.query("SELECT " + LOG_COLUMNS + " FROM journey.elk_logs WHERE journey_id = ? "
                + "OR trace_id IN (SELECT DISTINCT trace_id FROM journey.journey_events WHERE journey_id = ? AND trace_id != '') "
                + "ORDER BY log_time LIMIT 500", LOG_MAPPER, journeyId, journeyId);
    }

    public List<FailedJourney> recentFailures(int limit) {
        return jdbc.query("SELECT journey_id,any(journey_type) journey_type,max(event_time) failed_at,"
                        + "argMax(step_id,event_time) last_step,argMax(error_code,event_time) error_code "
                        + "FROM journey.journey_events WHERE event_type IN ('JOURNEY_FAILED','UPLOAD_FAILED') "
                        + "GROUP BY journey_id ORDER BY failed_at DESC LIMIT " + limit,
                (rs, i) -> new FailedJourney(rs.getString("journey_id"), rs.getString("journey_type"),
                        rs.getTimestamp("failed_at").toInstant(), rs.getString("last_step"),
                        rs.getString("error_code")));
    }
}

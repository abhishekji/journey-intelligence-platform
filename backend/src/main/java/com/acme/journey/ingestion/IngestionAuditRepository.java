package com.acme.journey.ingestion;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IngestionAuditRepository {

    public record AuditEntry(String ingestionId, String source, String fileName, Instant startedAt, Instant finishedAt,
                             long rowsRead, long rowsWritten, long rowsRejected, String status, String details) {
    }

    private final JdbcTemplate jdbc;

    public IngestionAuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(UUID id, IngestionResult r, String fileName, Instant started, Instant finished,
                       String status, String details) {
        jdbc.update("INSERT INTO journey.ingestion_audit (ingestion_id,source,file_name,started_at,finished_at,"
                        + "rows_read,rows_written,rows_rejected,status,details) VALUES (?,?,?,?,?,?,?,?,?,?)",
                id, r.source(), fileName, java.sql.Timestamp.from(started), java.sql.Timestamp.from(finished),
                r.rowsRead(), r.rowsWritten(), r.rowsRejected(), status, details);
    }

    public List<AuditEntry> recent(int limit) {
        int bounded = Math.max(1, Math.min(limit, 200));
        return jdbc.query("SELECT toString(ingestion_id) id,source,file_name,started_at,finished_at,rows_read,"
                        + "rows_written,rows_rejected,status,details FROM journey.ingestion_audit "
                        + "ORDER BY started_at DESC LIMIT " + bounded,
                (rs, i) -> new AuditEntry(rs.getString("id"), rs.getString("source"), rs.getString("file_name"),
                        rs.getTimestamp("started_at").toInstant(), rs.getTimestamp("finished_at").toInstant(),
                        rs.getLong("rows_read"), rs.getLong("rows_written"), rs.getLong("rows_rejected"),
                        rs.getString("status"), rs.getString("details")));
    }
}

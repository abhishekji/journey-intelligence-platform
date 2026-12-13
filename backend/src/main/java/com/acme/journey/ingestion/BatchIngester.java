package com.acme.journey.ingestion;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Template for streaming imports: subclasses parse their format into records and map them to rows; this class
 * owns batching (bounded memory), the enrichment hook, counters and rejection bookkeeping.
 */
public abstract class BatchIngester<T> {

    static final int BATCH_SIZE = 500;
    private static final int MAX_SAMPLE_ERRORS = 5;
    private static final Logger log = LoggerFactory.getLogger(BatchIngester.class);

    private final JdbcTemplate jdbc;

    protected BatchIngester(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Key used in the URL and audit table, e.g. {@code journeys}. */
    public abstract String key();

    /** Value stored in the audit table and returned to clients, e.g. {@code JOURNEY}. */
    public abstract String sourceName();

    protected abstract String insertSql();

    protected abstract void read(InputStream in, RowSink<T> sink) throws IOException;

    protected abstract Object[] toRow(T record);

    /** Cross-source correlation / normalisation applied to each batch just before it is written. */
    protected List<T> enrich(List<T> batch) {
        return batch;
    }

    /** Called after a batch was written to ClickHouse. */
    protected void written(List<T> batch) {
    }

    public final IngestionResult ingest(InputStream in) {
        Batch batch = new Batch();
        try {
            read(in, batch);
            batch.flush();
            return batch.result();
        } catch (Exception ex) {
            throw new IngestionException("Ingestion of " + sourceName() + " failed after " + batch.written
                    + " written rows: " + ex.getMessage(), batch.result(), ex);
        }
    }

    private final class Batch implements RowSink<T> {
        private final List<T> pending = new ArrayList<>(BATCH_SIZE);
        private final List<String> errors = new ArrayList<>();
        private long read;
        private long written;
        private long rejected;

        @Override
        public void accept(T record) {
            read++;
            pending.add(record);
            if (pending.size() >= BATCH_SIZE) {
                flush();
            }
        }

        @Override
        public void reject(String reason) {
            read++;
            rejected++;
            if (errors.size() < MAX_SAMPLE_ERRORS) {
                errors.add("record " + read + ": " + reason);
            }
            log.debug("{} record {} rejected: {}", sourceName(), read, reason);
        }

        void flush() {
            if (pending.isEmpty()) {
                return;
            }
            List<T> batch = enrich(List.copyOf(pending));
            pending.clear();
            jdbc.batchUpdate(insertSql(), batch.stream().map(BatchIngester.this::toRow).toList());
            written += batch.size();
            BatchIngester.this.written(batch);
        }

        IngestionResult result() {
            return new IngestionResult(sourceName(), read, written, rejected, List.copyOf(errors));
        }
    }
}

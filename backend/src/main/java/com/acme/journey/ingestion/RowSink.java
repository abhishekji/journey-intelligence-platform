package com.acme.journey.ingestion;

/** Receives parsed rows from a source reader; the framework batches, counts and writes them. */
public interface RowSink {
    void accept(Object[] row);

    void reject(String reason);
}

package com.acme.journey.ingestion;

/** Receives parsed records from a source reader; the framework batches, enriches, counts and writes them. */
public interface RowSink<T> {
    void accept(T record);

    void reject(String reason);
}

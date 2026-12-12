package com.acme.journey.ingestion;

import java.util.List;

public record IngestionResult(String source, long rowsRead, long rowsWritten, long rowsRejected,
                              List<String> sampleErrors) {
}

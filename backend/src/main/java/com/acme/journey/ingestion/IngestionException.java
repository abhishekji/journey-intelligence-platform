package com.acme.journey.ingestion;

import java.util.List;

public class IngestionException extends RuntimeException {

    private final IngestionResult partial;

    public IngestionException(String message, IngestionResult partial, Throwable cause) {
        super(message, cause);
        this.partial = partial;
    }

    public IngestionResult partial() {
        return partial;
    }

    public static IngestionException empty(String source, Throwable cause) {
        return new IngestionException("Ingestion of " + source + " failed", new IngestionResult(source, 0, 0, 0, List.of()), cause);
    }
}

package com.acme.journey.common.event;

import java.util.Map;

/** Published after rows were committed to ClickHouse (live consumer or batch import); {@code rows} is per source. */
public record RowsCommitted(Map<String, Long> rows) {

    public static RowsCommitted of(String source, long rows) {
        return new RowsCommitted(Map.of(source, rows));
    }
}

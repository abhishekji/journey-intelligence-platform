package com.acme.journey.common.web;

import java.time.LocalDate;

public record DateRange(LocalDate from, LocalDate to) {

    public static final String DEFAULT_FROM = "2025-10-01";
    public static final String DEFAULT_TO = "2026-12-31";

    public DateRange {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Both 'from' and 'to' dates are required.");
        }
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("'from' (%s) must not be after 'to' (%s).".formatted(from, to));
        }
    }
}

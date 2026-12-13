package com.acme.journey.correlation;

/**
 * Canonical spelling of the dimensions shared by all three sources, so journey events, Adobe rows and enriched
 * logs can be grouped and joined on the same values ("Loan Application", "loan-application" -> LOAN_APPLICATION).
 */
public final class Dimensions {

    private Dimensions() {
    }

    public static String canonical(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String c = value.trim().toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        return c.isEmpty() ? fallback : c;
    }
}

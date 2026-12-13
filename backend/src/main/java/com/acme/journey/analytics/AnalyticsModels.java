package com.acme.journey.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class AnalyticsModels {

    private AnalyticsModels() {
    }

    public record Summary(long started, long completed, long failed, BigDecimal revenue, long uploadFailures,
                          double conversionRate) {
    }

    public record DailyPoint(LocalDate day, long started, long completed, long failures) {
    }

    public record FunnelStep(String step, long journeys, long events) {
    }

    public record ServiceHealth(String service, long errors, double p95Ms) {
    }

    public record StatusCount(int statusCode, long count) {
    }

    public record ErrorCodeCount(String errorCode, long count) {
    }

    public record TechnicalOverview(List<ServiceHealth> errorsByService, List<StatusCount> statusCodes,
                                    List<ErrorCodeCount> topErrorCodes) {
    }

    public record Comparison(Summary current, Summary previous) {
    }

    /** Journey events (master data) vs Adobe reported numbers for one day and journey type. */
    public record ReconciliationRow(LocalDate day, String journeyType, long journeyStarts, long journeyCompletions,
                                    long adobeStarts, long adobeCompletions, long startsGap, long completionsGap) {
    }

    /** How ELK logs were linked to journeys at ingestion: DIRECT, TRACE, REQUEST or NONE. */
    public record CorrelationCount(String status, long logs) {
    }

    /** Log volume and errors per journey type, possible because logs inherit the journey type when stored. */
    public record JourneyTypeHealth(String journeyType, long logs, long errors, double p95Ms) {
    }

    public record CorrelationOverview(List<CorrelationCount> coverage, List<JourneyTypeHealth> byJourneyType) {
    }
}

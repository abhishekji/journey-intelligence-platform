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
}

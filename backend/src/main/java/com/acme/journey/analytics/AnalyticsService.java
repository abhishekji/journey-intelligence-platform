package com.acme.journey.analytics;

import com.acme.journey.analytics.AnalyticsModels.Comparison;
import com.acme.journey.analytics.AnalyticsModels.CorrelationOverview;
import com.acme.journey.analytics.AnalyticsModels.DailyPoint;
import com.acme.journey.analytics.AnalyticsModels.ReconciliationRow;
import com.acme.journey.analytics.AnalyticsModels.FunnelStep;
import com.acme.journey.analytics.AnalyticsModels.Summary;
import com.acme.journey.analytics.AnalyticsModels.TechnicalOverview;
import com.acme.journey.common.web.DateRange;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {

    private final AnalyticsRepository repository;

    public AnalyticsService(AnalyticsRepository repository) {
        this.repository = repository;
    }

    public Summary summary(DateRange range) {
        AnalyticsRepository.SummaryRow row = repository.summary(range);
        return new Summary(row.started(), row.completed(), row.failed(),
                row.revenue() == null ? BigDecimal.ZERO : row.revenue(), row.uploadFailures(),
                conversionRate(row.started(), row.completed()));
    }

    static double conversionRate(long started, long completed) {
        return started == 0 ? 0 : Math.round(completed * 10000.0 / started) / 100.0;
    }

    public List<DailyPoint> daily(DateRange range) {
        return repository.daily(range);
    }

    public List<FunnelStep> funnel(DateRange range) {
        return repository.funnel(range);
    }

    public TechnicalOverview technical(DateRange range) {
        return new TechnicalOverview(repository.errorsByService(range), repository.statusCodes(range),
                repository.topErrorCodes(range));
    }

    public List<ReconciliationRow> reconciliation(DateRange range) {
        return repository.reconciliation(range);
    }

    public CorrelationOverview correlation(DateRange range) {
        return new CorrelationOverview(repository.correlationCoverage(range), repository.healthByJourneyType(range));
    }

    public Comparison compare(DateRange current, DateRange previous) {
        return new Comparison(summary(current), summary(previous));
    }
}

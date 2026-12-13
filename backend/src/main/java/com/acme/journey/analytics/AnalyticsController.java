package com.acme.journey.analytics;

import com.acme.journey.analytics.AnalyticsModels.Comparison;
import com.acme.journey.analytics.AnalyticsModels.CorrelationOverview;
import com.acme.journey.analytics.AnalyticsModels.DailyPoint;
import com.acme.journey.analytics.AnalyticsModels.ReconciliationRow;
import com.acme.journey.analytics.AnalyticsModels.FunnelStep;
import com.acme.journey.analytics.AnalyticsModels.Summary;
import com.acme.journey.analytics.AnalyticsModels.TechnicalOverview;
import com.acme.journey.common.web.DateRange;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private static final String ISO = "yyyy-MM-dd";

    private final AnalyticsService service;

    public AnalyticsController(AnalyticsService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public Summary summary(@RequestParam(defaultValue = DateRange.DEFAULT_FROM) @DateTimeFormat(pattern = ISO) LocalDate from,
                           @RequestParam(defaultValue = DateRange.DEFAULT_TO) @DateTimeFormat(pattern = ISO) LocalDate to) {
        return service.summary(new DateRange(from, to));
    }

    @GetMapping("/daily")
    public List<DailyPoint> daily(@RequestParam(defaultValue = DateRange.DEFAULT_FROM) @DateTimeFormat(pattern = ISO) LocalDate from,
                                  @RequestParam(defaultValue = DateRange.DEFAULT_TO) @DateTimeFormat(pattern = ISO) LocalDate to) {
        return service.daily(new DateRange(from, to));
    }

    @GetMapping("/funnel")
    public List<FunnelStep> funnel(@RequestParam(defaultValue = DateRange.DEFAULT_FROM) @DateTimeFormat(pattern = ISO) LocalDate from,
                                   @RequestParam(defaultValue = DateRange.DEFAULT_TO) @DateTimeFormat(pattern = ISO) LocalDate to) {
        return service.funnel(new DateRange(from, to));
    }

    @GetMapping("/technical")
    public TechnicalOverview technical(@RequestParam(defaultValue = DateRange.DEFAULT_FROM) @DateTimeFormat(pattern = ISO) LocalDate from,
                                       @RequestParam(defaultValue = DateRange.DEFAULT_TO) @DateTimeFormat(pattern = ISO) LocalDate to) {
        return service.technical(new DateRange(from, to));
    }

    @GetMapping("/reconciliation")
    public List<ReconciliationRow> reconciliation(@RequestParam(defaultValue = DateRange.DEFAULT_FROM) @DateTimeFormat(pattern = ISO) LocalDate from,
                                                  @RequestParam(defaultValue = DateRange.DEFAULT_TO) @DateTimeFormat(pattern = ISO) LocalDate to) {
        return service.reconciliation(new DateRange(from, to));
    }

    @GetMapping("/correlation")
    public CorrelationOverview correlation(@RequestParam(defaultValue = DateRange.DEFAULT_FROM) @DateTimeFormat(pattern = ISO) LocalDate from,
                                           @RequestParam(defaultValue = DateRange.DEFAULT_TO) @DateTimeFormat(pattern = ISO) LocalDate to) {
        return service.correlation(new DateRange(from, to));
    }

    @GetMapping("/comparison")
    public Comparison comparison(@RequestParam @DateTimeFormat(pattern = ISO) LocalDate currentFrom,
                                 @RequestParam @DateTimeFormat(pattern = ISO) LocalDate currentTo,
                                 @RequestParam @DateTimeFormat(pattern = ISO) LocalDate previousFrom,
                                 @RequestParam @DateTimeFormat(pattern = ISO) LocalDate previousTo) {
        return service.compare(new DateRange(currentFrom, currentTo), new DateRange(previousFrom, previousTo));
    }
}

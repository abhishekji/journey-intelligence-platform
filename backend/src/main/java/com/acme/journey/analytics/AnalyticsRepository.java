package com.acme.journey.analytics;

import com.acme.journey.analytics.AnalyticsModels.CorrelationCount;
import com.acme.journey.analytics.AnalyticsModels.DailyPoint;
import com.acme.journey.analytics.AnalyticsModels.ErrorCodeCount;
import com.acme.journey.analytics.AnalyticsModels.FunnelStep;
import com.acme.journey.analytics.AnalyticsModels.JourneyTypeHealth;
import com.acme.journey.analytics.AnalyticsModels.ReconciliationRow;
import com.acme.journey.analytics.AnalyticsModels.ServiceHealth;
import com.acme.journey.analytics.AnalyticsModels.StatusCount;
import com.acme.journey.common.web.DateRange;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AnalyticsRepository {

    private static final String JOURNEY_RANGE = "toDate(event_time) BETWEEN toDate(?) AND toDate(?)";
    private static final String LOG_RANGE = "toDate(log_time) BETWEEN toDate(?) AND toDate(?)";

    private final JdbcTemplate jdbc;

    public AnalyticsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record SummaryRow(long started, long completed, long failed, BigDecimal revenue, long uploadFailures) {
    }

    public SummaryRow summary(DateRange r) {
        return jdbc.queryForObject("SELECT uniqExactIf(journey_id,event_type='JOURNEY_STARTED') started,"
                        + " uniqExactIf(journey_id,event_type='JOURNEY_COMPLETED') completed,"
                        + " uniqExactIf(journey_id,event_type='JOURNEY_FAILED') failed,"
                        + " sumIf(amount,event_type='PAYMENT_SUCCESS') revenue,"
                        + " countIf(event_type='UPLOAD_FAILED') upload_failures"
                        + " FROM journey.journey_events WHERE " + JOURNEY_RANGE,
                (rs, i) -> new SummaryRow(rs.getLong("started"), rs.getLong("completed"), rs.getLong("failed"),
                        rs.getBigDecimal("revenue"), rs.getLong("upload_failures")),
                r.from().toString(), r.to().toString());
    }

    public List<DailyPoint> daily(DateRange r) {
        return jdbc.query("SELECT toDate(event_time) day,"
                        + " uniqExactIf(journey_id,event_type='JOURNEY_STARTED') started,"
                        + " uniqExactIf(journey_id,event_type='JOURNEY_COMPLETED') completed,"
                        + " countIf(event_type='JOURNEY_FAILED') failures"
                        + " FROM journey.journey_events WHERE " + JOURNEY_RANGE + " GROUP BY day ORDER BY day",
                (rs, i) -> new DailyPoint(rs.getDate("day").toLocalDate(), rs.getLong("started"),
                        rs.getLong("completed"), rs.getLong("failures")),
                r.from().toString(), r.to().toString());
    }

    public List<FunnelStep> funnel(DateRange r) {
        return jdbc.query("SELECT step_id step,uniqExact(journey_id) journeys,count() events"
                        + " FROM journey.journey_events WHERE " + JOURNEY_RANGE
                        + " AND event_type IN ('STEP_STARTED','STEP_COMPLETED','UPLOAD_FAILED')"
                        + " GROUP BY step_id ORDER BY min(step_sequence)",
                (rs, i) -> new FunnelStep(rs.getString("step"), rs.getLong("journeys"), rs.getLong("events")),
                r.from().toString(), r.to().toString());
    }

    public List<ServiceHealth> errorsByService(DateRange r) {
        return jdbc.query("SELECT service,countIf(level IN ('ERROR','FATAL')) errors,quantile(0.95)(duration_ms) p95_ms"
                        + " FROM journey.elk_logs WHERE " + LOG_RANGE + " GROUP BY service ORDER BY errors DESC LIMIT 10",
                (rs, i) -> new ServiceHealth(rs.getString("service"), rs.getLong("errors"), rs.getDouble("p95_ms")),
                r.from().toString(), r.to().toString());
    }

    public List<StatusCount> statusCodes(DateRange r) {
        return jdbc.query("SELECT status_code,count() cnt FROM journey.elk_logs WHERE " + LOG_RANGE
                        + " GROUP BY status_code ORDER BY cnt DESC",
                (rs, i) -> new StatusCount(rs.getInt("status_code"), rs.getLong("cnt")),
                r.from().toString(), r.to().toString());
    }

    public List<ErrorCodeCount> topErrorCodes(DateRange r) {
        return jdbc.query("SELECT error_code,count() cnt FROM journey.elk_logs WHERE " + LOG_RANGE
                        + " AND error_code != '' GROUP BY error_code ORDER BY cnt DESC LIMIT 10",
                (rs, i) -> new ErrorCodeCount(rs.getString("error_code"), rs.getLong("cnt")),
                r.from().toString(), r.to().toString());
    }

    /** Joins journey events with Adobe daily numbers on day + journey_type (both canonicalised at ingestion). */
    public List<ReconciliationRow> reconciliation(DateRange r) {
        return jdbc.query("SELECT day, journey_type, sum(js) j_starts, sum(jc) j_comp, sum(a_s) a_starts, sum(a_c) a_comp FROM ("
                        + " SELECT toDate(event_time) day, journey_type,"
                        + " uniqExactIf(journey_id,event_type='JOURNEY_STARTED') js,"
                        + " uniqExactIf(journey_id,event_type='JOURNEY_COMPLETED') jc, toUInt64(0) a_s, toUInt64(0) a_c"
                        + " FROM journey.journey_events WHERE " + JOURNEY_RANGE + " GROUP BY day, journey_type"
                        + " UNION ALL"
                        + " SELECT report_date day, journey_type, toUInt64(0) js, toUInt64(0) jc,"
                        + " sum(journey_starts) a_s, sum(completions) a_c"
                        + " FROM journey.adobe_daily WHERE report_date BETWEEN toDate(?) AND toDate(?)"
                        + " GROUP BY day, journey_type) GROUP BY day, journey_type ORDER BY day, journey_type",
                (rs, i) -> {
                    long js = rs.getLong("j_starts");
                    long jc = rs.getLong("j_comp");
                    long as = rs.getLong("a_starts");
                    long ac = rs.getLong("a_comp");
                    return new ReconciliationRow(rs.getDate("day").toLocalDate(), rs.getString("journey_type"), js, jc,
                            as, ac, as - js, ac - jc);
                },
                r.from().toString(), r.to().toString(), r.from().toString(), r.to().toString());
    }

    public List<CorrelationCount> correlationCoverage(DateRange r) {
        return jdbc.query("SELECT correlation_status status, count() cnt FROM journey.elk_logs WHERE " + LOG_RANGE
                        + " GROUP BY status ORDER BY cnt DESC",
                (rs, i) -> new CorrelationCount(rs.getString("status"), rs.getLong("cnt")),
                r.from().toString(), r.to().toString());
    }

    public List<JourneyTypeHealth> healthByJourneyType(DateRange r) {
        return jdbc.query("SELECT journey_type, count() logs, countIf(level IN ('ERROR','FATAL')) errors,"
                        + " quantile(0.95)(duration_ms) p95_ms FROM journey.elk_logs WHERE " + LOG_RANGE
                        + " AND journey_type != '' GROUP BY journey_type ORDER BY errors DESC",
                (rs, i) -> new JourneyTypeHealth(rs.getString("journey_type"), rs.getLong("logs"),
                        rs.getLong("errors"), rs.getDouble("p95_ms")),
                r.from().toString(), r.to().toString());
    }
}

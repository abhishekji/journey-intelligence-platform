package com.acme.journey.correlation;

import com.acme.journey.ingestion.JourneyEvent;
import com.acme.journey.ingestion.LiveRecords.AdobeRow;
import com.acme.journey.ingestion.LiveRecords.ElkLog;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Pre-storage processing that ties the three sources together (applied to batch uploads and live Kafka batches):
 * <ul>
 *   <li>Journey events are the master data. Dimensions are canonicalised, and a missing trace id is filled from the
 *       ELK log that carries the same request id.</li>
 *   <li>ELK logs are resolved to a journey (directly, or via trace id, or via request id) and inherit that journey's
 *       type, channel and device. {@code correlation_status} records how the link was made (DIRECT, TRACE, REQUEST,
 *       NONE).</li>
 *   <li>Adobe rows get the same canonical journey_type / channel / device, which makes them joinable with journey
 *       events at day + dimension grain (see the reconciliation query).</li>
 * </ul>
 * Links are remembered in a bounded in-memory index; keys not found there are looked up in ClickHouse once per batch,
 * so correlation also works across batches, restarts and sources arriving in any order. Lookup failures never fail
 * ingestion: the record is stored uncorrelated.
 */
@Component
public class RecordCorrelator {

    public static final String DIRECT = "DIRECT";
    public static final String TRACE = "TRACE";
    public static final String REQUEST = "REQUEST";
    public static final String NONE = "NONE";

    private static final Logger log = LoggerFactory.getLogger(RecordCorrelator.class);
    private static final int MAX_ENTRIES = 100_000;

    record Link(String journeyId, String journeyType, String channel, String device) {
    }

    private final JdbcTemplate jdbc;
    private final MeterRegistry metrics;
    private final Map<String, Link> byJourney = lru();
    private final Map<String, Link> byTrace = lru();
    private final Map<String, Link> byRequest = lru();
    private final Map<String, String> traceByRequest = lru();

    public RecordCorrelator(JdbcTemplate jdbc, MeterRegistry metrics) {
        this.jdbc = jdbc;
        this.metrics = metrics;
    }

    private static <V> Map<String, V> lru() {
        return Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        });
    }

    public List<JourneyEvent> journeys(List<JourneyEvent> events) {
        List<JourneyEvent> normalised = events.stream().map(RecordCorrelator::normalise).toList();

        Set<String> unknownRequests = new LinkedHashSet<>();
        normalised.forEach(e -> {
            if (e.traceId().isEmpty() && !e.requestId().isEmpty() && !traceByRequest.containsKey(e.requestId())) {
                unknownRequests.add(e.requestId());
            }
        });
        loadTracesByRequest(unknownRequests);

        List<JourneyEvent> result = new ArrayList<>(normalised.size());
        for (JourneyEvent e : normalised) {
            String trace = e.traceId();
            if (trace.isEmpty() && !e.requestId().isEmpty()) {
                trace = traceByRequest.getOrDefault(e.requestId(), "");
                if (!trace.isEmpty()) {
                    count("JOURNEY", "trace_filled");
                }
            }
            JourneyEvent out = trace.equals(e.traceId()) ? e : withTrace(e, trace);
            learn(out);
            result.add(out);
        }
        return result;
    }

    public List<ElkLog> logs(List<ElkLog> logs) {
        Set<String> journeys = new LinkedHashSet<>();
        Set<String> traces = new LinkedHashSet<>();
        Set<String> requests = new LinkedHashSet<>();
        for (ElkLog l : logs) {
            if (!l.journeyId().isEmpty()) {
                if (!byJourney.containsKey(l.journeyId())) {
                    journeys.add(l.journeyId());
                }
                continue;
            }
            if (!l.traceId().isEmpty() && !byTrace.containsKey(l.traceId())) {
                traces.add(l.traceId());
            }
            if (!l.requestId().isEmpty() && !byRequest.containsKey(l.requestId())) {
                requests.add(l.requestId());
            }
        }
        loadLinks("journey_id", journeys, byJourney);
        loadLinks("trace_id", traces, byTrace);
        loadLinks("request_id", requests, byRequest);

        List<ElkLog> result = new ArrayList<>(logs.size());
        for (ElkLog l : logs) {
            result.add(correlate(l));
        }
        return result;
    }

    public List<AdobeRow> adobe(List<AdobeRow> rows) {
        return rows.stream().map(r -> new AdobeRow(r.reportDate(), r.reportSuite(),
                Dimensions.canonical(r.journeyType(), "UNKNOWN"), Dimensions.canonical(r.channel(), "DIRECT"),
                Dimensions.canonical(r.device(), "WEB"), r.visits(), r.uniqueVisitors(), r.journeyStarts(),
                r.completions(), r.orders(), r.revenue(), r.sourceRowId())).toList();
    }

    private ElkLog correlate(ElkLog l) {
        Link link = null;
        String status = NONE;
        if (!l.journeyId().isEmpty()) {
            link = byJourney.get(l.journeyId());
            status = DIRECT;
        } else if (!l.traceId().isEmpty() && (link = byTrace.get(l.traceId())) != null) {
            status = TRACE;
        } else if (!l.requestId().isEmpty() && (link = byRequest.get(l.requestId())) != null) {
            status = REQUEST;
        }
        count("ELK", status.toLowerCase());

        String journeyId = link != null ? link.journeyId() : l.journeyId();
        if (!journeyId.isEmpty()) {
            Link known = link != null ? link : new Link(journeyId, "", "", "");
            if (!l.traceId().isEmpty()) {
                byTrace.putIfAbsent(l.traceId(), known);
            }
            if (!l.requestId().isEmpty()) {
                byRequest.putIfAbsent(l.requestId(), known);
                if (!l.traceId().isEmpty()) {
                    traceByRequest.putIfAbsent(l.requestId(), l.traceId());
                }
            }
        }
        return new ElkLog(l.logId(), l.logTime(), journeyId, l.traceId(), l.requestId(), l.service(),
                l.environment(), l.level(), l.endpoint(), l.method(), l.statusCode(), l.durationMs(), l.errorCode(),
                l.message(), link == null ? "" : link.journeyType(), link == null ? "" : link.channel(),
                link == null ? "" : link.device(), status);
    }

    private static JourneyEvent normalise(JourneyEvent e) {
        return new JourneyEvent(e.eventId(), e.journeyId(), e.customerRef(), e.sessionId(),
                Dimensions.canonical(e.journeyType(), "APPLICATION"),
                Dimensions.canonical(e.eventType(), "STEP_STARTED"), e.stepId(), e.stepSequence(), e.eventTime(),
                Dimensions.canonical(e.channel(), "DIRECT"), Dimensions.canonical(e.device(), "WEB"),
                Dimensions.canonical(e.status(), "SUCCESS"), e.traceId(), e.requestId(), e.amount(), e.currency(),
                e.fileSizeBytes(), e.durationMs(), e.errorCode(), e.source());
    }

    private static JourneyEvent withTrace(JourneyEvent e, String trace) {
        return new JourneyEvent(e.eventId(), e.journeyId(), e.customerRef(), e.sessionId(), e.journeyType(),
                e.eventType(), e.stepId(), e.stepSequence(), e.eventTime(), e.channel(), e.device(), e.status(), trace,
                e.requestId(), e.amount(), e.currency(), e.fileSizeBytes(), e.durationMs(), e.errorCode(), e.source());
    }

    private void learn(JourneyEvent e) {
        Link link = new Link(e.journeyId(), e.journeyType(), e.channel(), e.device());
        byJourney.put(e.journeyId(), link);
        if (!e.traceId().isEmpty()) {
            byTrace.put(e.traceId(), link);
        }
        if (!e.requestId().isEmpty()) {
            byRequest.put(e.requestId(), link);
            if (!e.traceId().isEmpty()) {
                traceByRequest.put(e.requestId(), e.traceId());
            }
        }
    }

    private void loadTracesByRequest(Collection<String> requestIds) {
        if (requestIds.isEmpty()) {
            return;
        }
        try {
            jdbc.query("SELECT request_id, any(trace_id) trace_id FROM journey.elk_logs WHERE request_id IN ("
                            + placeholders(requestIds.size()) + ") AND trace_id != '' GROUP BY request_id",
                    rs -> {
                        traceByRequest.put(rs.getString("request_id"), rs.getString("trace_id"));
                    }, requestIds.toArray());
        } catch (RuntimeException ex) {
            log.warn("Trace lookup for {} request ids failed, storing without enrichment: {}", requestIds.size(),
                    ex.getMessage());
        }
    }

    /** {@code keyColumn} is one of three fixed column names, never user input. */
    private void loadLinks(String keyColumn, Collection<String> keys, Map<String, Link> target) {
        if (keys.isEmpty()) {
            return;
        }
        try {
            jdbc.query("SELECT " + keyColumn + " k, any(journey_id) j, any(journey_type) t, any(channel) c,"
                            + " any(device) d FROM journey.journey_events WHERE " + keyColumn + " IN ("
                            + placeholders(keys.size()) + ") GROUP BY " + keyColumn,
                    rs -> {
                        target.put(rs.getString("k"), new Link(rs.getString("j"), rs.getString("t"),
                                rs.getString("c"), rs.getString("d")));
                    }, keys.toArray());
        } catch (RuntimeException ex) {
            log.warn("Journey lookup by {} for {} keys failed, storing without enrichment: {}", keyColumn,
                    keys.size(), ex.getMessage());
        }
    }

    private static String placeholders(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }

    private void count(String source, String outcome) {
        metrics.counter("journey.correlation", "source", source, "outcome", outcome).increment();
    }
}

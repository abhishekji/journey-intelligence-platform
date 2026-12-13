package com.acme.journey.live;

import com.acme.journey.analytics.AnalyticsModels.DailyPoint;
import com.acme.journey.analytics.AnalyticsModels.FunnelStep;
import com.acme.journey.analytics.AnalyticsModels.Summary;
import com.acme.journey.analytics.AnalyticsModels.TechnicalOverview;
import com.acme.journey.analytics.AnalyticsService;
import com.acme.journey.common.event.RowsCommitted;
import com.acme.journey.common.web.DateRange;
import com.acme.journey.observability.ObservabilityService;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Pushes query results to browsers. Each subscription names a topic plus parameters (a date range, log filters,
 * ...); when rows are committed the hub re-runs the existing analytics/observability queries once per distinct
 * subscription (shared by every client with the same parameters) and streams the result, so the UI never has to
 * call the REST API to stay current. At most one push per second, whatever the ingest rate.
 */
@Component
public class LiveHub {

    public record Dashboard(Summary summary, List<DailyPoint> daily, List<FunnelStep> funnel,
                            TechnicalOverview technical) {
    }

    public record Snapshot(String topic, Object data, Map<String, Long> rows, Instant at) {
    }

    private record Topic(Set<String> allowedParams, Function<Map<String, String>, Object> snapshot) {
    }

    private record Subscription(String key, String topic, Map<String, String> params, SseEmitter emitter) {
    }

    private static final Logger log = LoggerFactory.getLogger(LiveHub.class);
    private static final long EMITTER_TIMEOUT_MS = 60 * 60 * 1000L;
    private static final int MAX_SUBSCRIPTIONS = 200;
    private static final int HEARTBEAT_EVERY_TICKS = 15;

    private final Map<String, Topic> topics = new LinkedHashMap<>();
    private final CopyOnWriteArrayList<Subscription> subscriptions = new CopyOnWriteArrayList<>();
    private final AtomicBoolean dirty = new AtomicBoolean();
    private final Map<String, Long> pendingRows = new ConcurrentHashMap<>();
    private final AtomicInteger idleTicks = new AtomicInteger();

    public LiveHub(AnalyticsService analytics, ObservabilityService observability) {
        topics.put("dashboard", new Topic(Set.of("from", "to"), p -> {
            DateRange range = new DateRange(date(p, "from", DateRange.DEFAULT_FROM), date(p, "to", DateRange.DEFAULT_TO));
            return new Dashboard(analytics.summary(range), analytics.daily(range), analytics.funnel(range),
                    analytics.technical(range));
        }));
        topics.put("logs", new Topic(Set.of("service", "level", "journeyId", "traceId", "requestId", "from", "to",
                "limit"), p -> observability.searchLogs(p.get("service"), p.get("level"), p.get("journeyId"),
                p.get("traceId"), p.get("requestId"), p.get("from"), p.get("to"), integer(p, "limit", 100))));
        topics.put("failures", new Topic(Set.of("limit"),
                p -> observability.recentFailures(integer(p, "limit", 20))));
        topics.put("trace", new Topic(Set.of("journeyId"), p -> observability.trace(p.get("journeyId"))));
        topics.put("system", new Topic(Set.of(), p -> observability.status()));
    }

    /** Registers the client and sends the current snapshot immediately, then on every change. */
    public SseEmitter subscribe(String topicName, Map<String, String> requested) {
        Topic topic = topics.get(topicName);
        if (topic == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown live topic '" + topicName
                    + "'. Supported: " + topics.keySet());
        }
        if (subscriptions.size() >= MAX_SUBSCRIPTIONS) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many live subscriptions.");
        }
        Map<String, String> params = new TreeMap<>();
        requested.forEach((k, v) -> {
            if (topic.allowedParams().contains(k) && v != null && !v.isBlank()) {
                params.put(k, v.trim());
            }
        });
        Object initial = topic.snapshot().apply(params);

        Subscription sub = new Subscription(topicName + params, topicName, params, new SseEmitter(EMITTER_TIMEOUT_MS));
        sub.emitter().onCompletion(() -> subscriptions.remove(sub));
        sub.emitter().onTimeout(() -> subscriptions.remove(sub));
        sub.emitter().onError(e -> subscriptions.remove(sub));
        subscriptions.add(sub);
        send(sub, new Snapshot(topicName, initial, Map.of(), Instant.now()));
        return sub.emitter();
    }

    @EventListener
    void onRowsCommitted(RowsCommitted event) {
        event.rows().forEach((source, n) -> pendingRows.merge(source, n, Long::sum));
        dirty.set(true);
    }

    public int subscribers() {
        return subscriptions.size();
    }

    @Scheduled(fixedRate = 1000)
    void tick() {
        if (subscriptions.isEmpty()) {
            dirty.set(false);
            pendingRows.clear();
            return;
        }
        if (!dirty.getAndSet(false)) {
            if (idleTicks.incrementAndGet() >= HEARTBEAT_EVERY_TICKS) {
                idleTicks.set(0);
                subscriptions.forEach(s -> sendRaw(s, SseEmitter.event().comment("keep-alive")));
            }
            return;
        }
        idleTicks.set(0);
        Map<String, Long> rows = new HashMap<>();
        pendingRows.keySet().forEach(k -> {
            Long n = pendingRows.remove(k);
            if (n != null) {
                rows.put(k, n);
            }
        });

        Map<String, List<Subscription>> byKey = new LinkedHashMap<>();
        subscriptions.forEach(s -> byKey.computeIfAbsent(s.key(), k -> new CopyOnWriteArrayList<>()).add(s));
        byKey.forEach((key, subs) -> {
            Subscription first = subs.get(0);
            try {
                Object data = topics.get(first.topic()).snapshot().apply(first.params());
                Snapshot snapshot = new Snapshot(first.topic(), data, rows, Instant.now());
                subs.forEach(s -> send(s, snapshot));
            } catch (RuntimeException ex) {
                log.warn("Live snapshot {} failed, keeping last pushed data: {}", key, ex.getMessage());
            }
        });
    }

    private void send(Subscription sub, Snapshot snapshot) {
        sendRaw(sub, SseEmitter.event().name("snapshot").data(snapshot));
    }

    private void sendRaw(Subscription sub, SseEmitter.SseEventBuilder event) {
        try {
            sub.emitter().send(event);
        } catch (IOException | IllegalStateException ex) {
            subscriptions.remove(sub);
            log.debug("Dropped live subscriber {}: {}", sub.key(), ex.getMessage());
        }
    }

    private static LocalDate date(Map<String, String> p, String key, String fallback) {
        return LocalDate.parse(p.getOrDefault(key, fallback));
    }

    private static int integer(Map<String, String> p, String key, int fallback) {
        return p.containsKey(key) ? Integer.parseInt(p.get(key)) : fallback;
    }
}

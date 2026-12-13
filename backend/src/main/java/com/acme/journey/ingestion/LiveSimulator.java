package com.acme.journey.ingestion;

import com.acme.journey.ingestion.LiveIngestService.Source;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Demo traffic generator, off by default. It pushes synthetic events through the same path real producers
 * use (LiveIngestService -> Kafka -> ClickHouse), so it exercises the whole real-time pipeline.
 */
@Component
@ConditionalOnProperty(name = "app.live.simulator.enabled", havingValue = "true")
public class LiveSimulator {

    private static final Logger log = LoggerFactory.getLogger(LiveSimulator.class);
    private static final List<String> TYPES = List.of("LOAN_APPLICATION", "CARD_APPLICATION", "ACCOUNT_OPENING");
    private static final List<String> STEPS = List.of("APPLICATION_START", "PERSONAL_DETAILS", "DOCUMENT_UPLOAD",
            "VALIDATION", "REVIEW", "PAYMENT", "SUBMISSION");
    private static final List<String> SERVICES = List.of("gateway", "document-service", "payment-service");
    private static final List<String> ERRORS = List.of("API_TIMEOUT", "DOWNSTREAM_ERROR", "RATE_LIMITED",
            "UPLOAD_VALIDATION_FAILED");
    private static final List<String> CHANNELS = List.of("WEB", "PARTNER", "PAID_SEARCH");
    private static final List<String> DEVICES = List.of("MOBILE", "WEB", "TABLET");

    private final LiveIngestService live;
    private final ObjectMapper mapper;
    private final int journeysPerTick;

    public LiveSimulator(LiveIngestService live, ObjectMapper mapper,
                         @Value("${app.live.simulator.journeys-per-second:3}") int journeysPerTick) {
        this.live = live;
        this.mapper = mapper;
        this.journeysPerTick = Math.max(1, journeysPerTick);
        log.info("Live simulator enabled: ~{} journeys/second", this.journeysPerTick);
    }

    @Scheduled(fixedRate = 1000, initialDelay = 5000)
    void tick() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ArrayNode journeys = mapper.createArrayNode();
        ArrayNode logs = mapper.createArrayNode();
        for (int i = 0; i < journeysPerTick; i++) {
            journey(rnd, journeys, logs);
        }
        ArrayNode adobe = mapper.createArrayNode();
        ObjectNode row = adobe.addObject();
        row.put("report_suite", "demo-prod-suite");
        row.put("journey_type", TYPES.get(rnd.nextInt(TYPES.size())));
        row.put("channel", CHANNELS.get(rnd.nextInt(CHANNELS.size())));
        row.put("device", DEVICES.get(rnd.nextInt(DEVICES.size())));
        row.put("visits", rnd.nextInt(5, 40));
        row.put("unique_visitors", rnd.nextInt(3, 30));
        row.put("journey_starts", rnd.nextInt(1, 10));
        row.put("completions", rnd.nextInt(0, 5));
        row.put("orders", rnd.nextInt(0, 3));
        row.put("revenue", rnd.nextInt(0, 5000));
        try {
            live.submit(Source.JOURNEYS, journeys);
            live.submit(Source.LOGS, logs);
            live.submit(Source.ADOBE, adobe);
        } catch (RuntimeException ex) {
            log.warn("Simulator tick skipped: {}", ex.getMessage());
        }
    }

    private void journey(ThreadLocalRandom rnd, ArrayNode journeys, ArrayNode logs) {
        String id = "LIVE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String type = TYPES.get(rnd.nextInt(TYPES.size()));
        String channel = CHANNELS.get(rnd.nextInt(CHANNELS.size()));
        String device = DEVICES.get(rnd.nextInt(DEVICES.size()));
        boolean fails = rnd.nextInt(100) < 15;
        int lastStep = fails ? rnd.nextInt(2, STEPS.size()) : STEPS.size();

        event(journeys, id, type, "JOURNEY_STARTED", STEPS.get(0), 1, channel, device, "SUCCESS", 0, "");
        for (int s = 0; s < lastStep; s++) {
            event(journeys, id, type, "STEP_COMPLETED", STEPS.get(s), s + 1, channel, device, "SUCCESS", 0, "");
            ObjectNode l = logs.addObject();
            l.put("journey_id", id);
            l.put("trace_id", "TRACE-" + id);
            l.put("request_id", "REQ-" + UUID.randomUUID().toString().substring(0, 8));
            l.put("service", SERVICES.get(rnd.nextInt(SERVICES.size())));
            l.put("level", "INFO");
            l.put("endpoint", "/api/journeys");
            l.put("method", "POST");
            l.put("status_code", 200);
            l.put("duration_ms", rnd.nextInt(50, 2500));
            l.put("message", "Request completed");
        }
        if (fails) {
            String error = ERRORS.get(rnd.nextInt(ERRORS.size()));
            event(journeys, id, type, "JOURNEY_FAILED", STEPS.get(lastStep - 1), lastStep, channel, device,
                    "FAILURE", 0, error);
            ObjectNode l = logs.addObject();
            l.put("journey_id", id);
            l.put("trace_id", "TRACE-" + id);
            l.put("request_id", "REQ-" + UUID.randomUUID().toString().substring(0, 8));
            l.put("service", SERVICES.get(rnd.nextInt(SERVICES.size())));
            l.put("level", "ERROR");
            l.put("endpoint", "/api/documents/upload");
            l.put("method", "POST");
            l.put("status_code", 500);
            l.put("duration_ms", rnd.nextInt(500, 5000));
            l.put("error_code", error);
            l.put("message", "Request failed; inspect correlated trace");
        } else {
            event(journeys, id, type, "PAYMENT_SUCCESS", "PAYMENT", 6, channel, device, "SUCCESS",
                    rnd.nextInt(1000, 20000), "");
            event(journeys, id, type, "JOURNEY_COMPLETED", "SUBMISSION", 7, channel, device, "SUCCESS", 0, "");
        }
    }

    private static void event(ArrayNode out, String journeyId, String type, String eventType, String step, int seq,
                              String channel, String device, String status, int amount, String error) {
        ObjectNode e = out.addObject();
        e.put("journey_id", journeyId);
        e.put("customer_ref", "CUST-" + journeyId);
        e.put("session_id", "SES-" + journeyId);
        e.put("journey_type", type);
        e.put("event_type", eventType);
        e.put("step_id", step);
        e.put("step_sequence", seq);
        e.put("event_time", Instant.now().toString());
        e.put("channel", channel);
        e.put("device", device);
        e.put("status", status);
        e.put("trace_id", "TRACE-" + journeyId);
        e.put("request_id", "REQ-" + UUID.randomUUID().toString().substring(0, 8));
        e.put("amount", amount);
        e.put("error_code", error);
    }
}

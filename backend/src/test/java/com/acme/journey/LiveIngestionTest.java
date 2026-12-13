package com.acme.journey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.acme.journey.correlation.RecordCorrelator;
import com.acme.journey.ingestion.JourneyEvent;
import com.acme.journey.ingestion.LiveEventConsumer;
import com.acme.journey.ingestion.LiveIngestService;
import com.acme.journey.ingestion.LiveIngestService.LiveResult;
import com.acme.journey.ingestion.LiveIngestService.LiveUnavailableException;
import com.acme.journey.ingestion.LiveIngestService.Source;
import com.acme.journey.common.event.RowsCommitted;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;

class LiveIngestionTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
    private final LiveIngestService service = new LiveIngestService(kafka, new SimpleMeterRegistry());

    private JsonNode json(String s) throws Exception {
        return mapper.readTree(s);
    }

    @Test
    void validRecordsArePublishedAndInvalidOnesRejectedWithReasons() throws Exception {
        when(kafka.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));

        LiveResult result = service.submit(Source.JOURNEYS, json(
                "[{\"journey_id\":\"J-1\",\"event_type\":\"JOURNEY_STARTED\"},"
                        + "{\"event_type\":\"JOURNEY_STARTED\"},"
                        + "{\"journey_id\":\"J-3\",\"event_time\":\"not-a-time\"}]"));

        assertEquals(1, result.accepted());
        assertEquals(2, result.rejected());
        verify(kafka).send(eq(LiveIngestService.JOURNEY_TOPIC), eq("J-1"), any(JourneyEvent.class));
    }

    @Test
    void brokerFailureIsSurfacedSoTheProducerRetries() throws Exception {
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

        assertThrows(LiveUnavailableException.class,
                () -> service.submit(Source.LOGS, json("{\"service\":\"gateway\",\"level\":\"ERROR\"}")));
    }

    @Test
    void emptyBodyIsRejected() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.submit(Source.ADOBE, json("[]")));
    }

    @Test
    void consumerWritesValidRowsSkipsPoisonAndNotifiesClients() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        LiveEventConsumer consumer = new LiveEventConsumer(jdbc, mapper, events, new SimpleMeterRegistry(),
                new RecordCorrelator(jdbc, new SimpleMeterRegistry()));
        JourneyEvent event = new JourneyEvent(java.util.UUID.randomUUID(), "J-1", "", "", "LOAN_APPLICATION",
                "JOURNEY_STARTED", "APPLICATION_START", 1, Instant.now(), "WEB", "WEB", "SUCCESS", "", "",
                java.math.BigDecimal.ZERO, "INR", 0, 0, "", "JOURNEY");

        var method = LiveEventConsumer.class.getDeclaredMethod("journeys", List.class);
        method.setAccessible(true);
        method.invoke(consumer, List.of(mapper.writeValueAsString(event), "{not json"));

        verify(jdbc).batchUpdate(anyString(), anyList());
        verify(events).publishEvent(RowsCommitted.of("JOURNEY", 1));
    }

    @Test
    void consumerDoesNothingWhenEveryPayloadIsPoison() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        LiveEventConsumer consumer = new LiveEventConsumer(jdbc, mapper, events, new SimpleMeterRegistry(),
                new RecordCorrelator(jdbc, new SimpleMeterRegistry()));

        var method = LiveEventConsumer.class.getDeclaredMethod("logs", List.class);
        method.setAccessible(true);
        method.invoke(consumer, List.of("garbage"));

        verify(jdbc, never()).batchUpdate(anyString(), anyList());
    }
}

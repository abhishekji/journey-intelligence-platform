package com.acme.journey.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.acme.journey.analytics.AnalyticsService;
import com.acme.journey.common.event.RowsCommitted;
import com.acme.journey.observability.ObservabilityService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class LiveHubTest {

    private final AnalyticsService analytics = mock(AnalyticsService.class);
    private final ObservabilityService observability = mock(ObservabilityService.class);
    private final LiveHub hub = new LiveHub(analytics, observability);

    @Test
    void subscribingComputesTheInitialSnapshotAndEachCommitRecomputesItOncePerDistinctSubscription() {
        hub.subscribe("dashboard", Map.of("from", "2026-12-01", "to", "2026-12-31"));
        hub.subscribe("dashboard", Map.of("to", "2026-12-31", "from", "2026-12-01", "ignored", "x"));
        verify(analytics, times(2)).summary(any());

        hub.onRowsCommitted(RowsCommitted.of("JOURNEY", 5));
        hub.tick();

        // both clients share one range, so the commit costs a single extra query set
        verify(analytics, times(3)).summary(any());
        assertEquals(2, hub.subscribers());
    }

    @Test
    void idleTicksDoNotQuery() {
        hub.subscribe("failures", Map.of());
        hub.tick();
        verify(observability, times(1)).recentFailures(20);
    }

    @Test
    void unknownTopicAndBadParamsAreRejected() {
        assertThrows(ResponseStatusException.class, () -> hub.subscribe("nope", Map.of()));
        assertThrows(RuntimeException.class, () -> hub.subscribe("dashboard", Map.of("from", "banana")));
        assertEquals(0, hub.subscribers());
    }
}

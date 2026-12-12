package com.acme.journey.observability;

import com.acme.journey.observability.ObservabilityModels.FailedJourney;
import com.acme.journey.observability.ObservabilityModels.JourneyTrace;
import com.acme.journey.observability.ObservabilityModels.LogEntry;
import com.acme.journey.observability.ObservabilityModels.SystemStatus;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/observability")
public class ObservabilityController {

    private final ObservabilityService service;

    public ObservabilityController(ObservabilityService service) {
        this.service = service;
    }

    @GetMapping("/status")
    public SystemStatus status() {
        return service.status();
    }

    @GetMapping("/logs")
    public List<LogEntry> logs(@RequestParam(required = false) String service,
                               @RequestParam(required = false) String level,
                               @RequestParam(required = false) String journeyId,
                               @RequestParam(required = false) String traceId,
                               @RequestParam(required = false) String requestId,
                               @RequestParam(required = false) String from,
                               @RequestParam(required = false) String to,
                               @RequestParam(defaultValue = "100") int limit) {
        return this.service.searchLogs(service, level, journeyId, traceId, requestId, from, to, limit);
    }

    @GetMapping("/journeys/failed")
    public List<FailedJourney> failedJourneys(@RequestParam(defaultValue = "20") int limit) {
        return service.recentFailures(limit);
    }

    @GetMapping("/journeys/{journeyId}/trace")
    public JourneyTrace trace(@PathVariable String journeyId) {
        return service.trace(journeyId);
    }
}

package com.acme.journey.ingestion;

import com.acme.journey.ingestion.LiveIngestService.LiveResult;
import com.acme.journey.ingestion.LiveIngestService.Source;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Real-time ingestion (one record or an array per call). */
@RestController
@RequestMapping("/api/live")
public class LiveController {

    private final LiveIngestService service;

    public LiveController(LiveIngestService service) {
        this.service = service;
    }

    @PostMapping(value = "/journeys", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LiveResult journeys(@RequestBody JsonNode body) {
        return service.submit(Source.JOURNEYS, body);
    }

    @PostMapping(value = "/logs", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LiveResult logs(@RequestBody JsonNode body) {
        return service.submit(Source.LOGS, body);
    }

    @PostMapping(value = "/adobe", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public LiveResult adobe(@RequestBody JsonNode body) {
        return service.submit(Source.ADOBE, body);
    }
}

package com.acme.journey.ingestion;

import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ingestion")
public class IngestionController {

    private final IngestionService service;

    public IngestionController(IngestionService service) {
        this.service = service;
    }

    /** {@code source} is one of: journeys, adobe, elk. */
    @PostMapping(value = "/{source}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public IngestionResult ingest(@PathVariable String source, @RequestPart("file") MultipartFile file) {
        return service.ingest(source, file);
    }

    @GetMapping("/audit")
    public List<IngestionAuditRepository.AuditEntry> audit(@RequestParam(defaultValue = "50") int limit) {
        return service.recentAudit(limit);
    }
}

package com.acme.journey.common.web;

import com.acme.journey.ingestion.IngestionException;
import com.acme.journey.ingestion.LiveIngestService;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Converts every failure into an RFC 7807 problem response carrying the correlation id. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage());
    }

    @ExceptionHandler(IngestionException.class)
    ProblemDetail ingestion(IngestionException ex) {
        log.error("Ingestion failed", ex);
        boolean storeDown = ex.getCause() instanceof DataAccessException;
        return problem(storeDown ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.INTERNAL_SERVER_ERROR,
                "Ingestion failed",
                storeDown ? "ClickHouse is unavailable; nothing further was written. " + summary(ex) : summary(ex));
    }

    @ExceptionHandler(LiveIngestService.LiveUnavailableException.class)
    ProblemDetail liveUnavailable(LiveIngestService.LiveUnavailableException ex) {
        log.error("Live ingestion unavailable", ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Event broker unavailable",
                "The records were not accepted; retry the request. " + ex.getMessage());
    }

    private static String summary(IngestionException ex) {
        return "%d read, %d written, %d rejected before the failure."
                .formatted(ex.partial().rowsRead(), ex.partial().rowsWritten(), ex.partial().rowsRejected());
    }

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail store(DataAccessException ex) {
        log.error("Analytics store failure", ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Analytics store unavailable",
                "ClickHouse could not complete the request. Check /api/observability/status.");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error",
                "An unexpected error occurred. Quote the requestId when reporting it.");
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail pd) {
            pd.setProperty("requestId", MDC.get(CorrelationIdFilter.MDC_KEY));
        }
        return response;
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        pd.setType(URI.create("about:blank"));
        pd.setProperty("requestId", MDC.get(CorrelationIdFilter.MDC_KEY));
        return pd;
    }
}

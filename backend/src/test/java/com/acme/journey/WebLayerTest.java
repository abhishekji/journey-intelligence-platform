package com.acme.journey;

import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.acme.journey.analytics.AnalyticsController;
import com.acme.journey.analytics.AnalyticsModels.Summary;
import com.acme.journey.analytics.AnalyticsService;
import com.acme.journey.common.web.CorrelationIdFilter;
import com.acme.journey.common.web.GlobalExceptionHandler;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class WebLayerTest {

    private final AnalyticsService service = mock(AnalyticsService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AnalyticsController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new CorrelationIdFilter())
            .build();

    @Test
    void invalidRangeReturnsProblemWithRequestId() throws Exception {
        mvc.perform(get("/api/analytics/summary?from=2026-02-01&to=2026-01-01").header("X-Request-Id", "req-123"))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("X-Request-Id", "req-123"))
                .andExpect(jsonPath("$.requestId").value("req-123"))
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    @Test
    void malformedDateIsBadRequest() throws Exception {
        mvc.perform(get("/api/analytics/summary?from=banana")).andExpect(status().isBadRequest());
    }

    @Test
    void unsafeInboundRequestIdIsReplaced() throws Exception {
        when(service.summary(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new Summary(10, 5, 1, BigDecimal.ZERO, 0, 50.0));
        mvc.perform(get("/api/analytics/summary").header("X-Request-Id", "bad id\twith spaces"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.conversionRate").value(50.0));
    }
}

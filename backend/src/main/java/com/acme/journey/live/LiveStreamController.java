package com.acme.journey.live;

import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** SSE endpoint: {@code /api/live/stream/{topic}?...} streams that topic's data whenever it changes. */
@RestController
@RequestMapping("/api/live/stream")
public class LiveStreamController {

    private final LiveHub hub;

    public LiveStreamController(LiveHub hub) {
        this.hub = hub;
    }

    @GetMapping(value = "/{topic}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable String topic, @RequestParam Map<String, String> params) {
        return hub.subscribe(topic, params);
    }
}

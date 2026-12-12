package com.acme.journey.sync;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SourceSyncJob {

    private static final Logger log = LoggerFactory.getLogger(SourceSyncJob.class);

    private final boolean enabled;

    public SourceSyncJob(@Value("${app.sync.enabled:true}") boolean enabled) {
        this.enabled = enabled;
    }

    @Scheduled(cron = "${app.sync.cron:0 15 1 * * *}")
    public void dailySync() {
        if (enabled) {
            log.info("Daily source sync tick. Real Adobe/ELK/Journey adapters need credentials, pagination and durable checkpoints.");
        }
    }
}

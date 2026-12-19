package com.tracelens.service.processing;

import com.tracelens.commons.config.AsyncProcessingConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Asynchronous worker dispatcher running on a bounded executor to normalize ingested telemetry batches.
 */
@Component
public class TelemetryProcessingAsyncDispatcher {

    private static final Logger log = LoggerFactory.getLogger(TelemetryProcessingAsyncDispatcher.class);

    private final TelemetryProcessingService processingService;

    public TelemetryProcessingAsyncDispatcher(TelemetryProcessingService processingService) {
        this.processingService = processingService;
    }

    @Async(AsyncProcessingConfig.TELEMETRY_PROCESSING_EXECUTOR)
    public void dispatchBatch(List<UUID> processingRecordIds) {
        if (processingRecordIds == null || processingRecordIds.isEmpty()) {
            return;
        }
        for (UUID recordId : processingRecordIds) {
            try {
                processingService.processRecord(recordId);
            } catch (Exception ex) {
                log.warn("Unexpected error dispatching telemetry processing record {}: {}",
                        recordId, ex.getClass().getSimpleName());
            }
        }
    }
}

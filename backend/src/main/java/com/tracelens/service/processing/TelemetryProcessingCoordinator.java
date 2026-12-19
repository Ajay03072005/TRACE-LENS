package com.tracelens.service.processing;

import com.tracelens.commons.config.ProcessingProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges committed ingestion transactions and scheduled recovery polling with telemetry normalization.
 */
@Component
public class TelemetryProcessingCoordinator {

    private final TelemetryProcessingAsyncDispatcher asyncDispatcher;
    private final TelemetryProcessingService processingService;
    private final ProcessingProperties properties;

    public TelemetryProcessingCoordinator(
            TelemetryProcessingAsyncDispatcher asyncDispatcher,
            TelemetryProcessingService processingService,
            ProcessingProperties properties
    ) {
        this.asyncDispatcher = asyncDispatcher;
        this.processingService = processingService;
        this.properties = properties;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTelemetryQueued(TelemetryProcessingEvent event) {
        if (!properties.asyncEnabled() || event == null || event.processingRecordIds().isEmpty()) {
            return;
        }
        asyncDispatcher.dispatchBatch(event.processingRecordIds());
    }

    @Scheduled(fixedDelayString = "${tracelens.processing.poll-interval-ms:5000}")
    public void pollPendingAndRetryableRecords() {
        processingService.processPendingBatch();
    }
}

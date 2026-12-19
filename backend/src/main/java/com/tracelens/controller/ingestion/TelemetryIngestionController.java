package com.tracelens.controller.ingestion;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.ingestion.TelemetryIngestionResponse;
import com.tracelens.service.ingestion.LogIngestionService;
import com.tracelens.service.ingestion.MetricIngestionService;
import com.tracelens.service.ingestion.TraceIngestionService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API-key authenticated ingestion endpoints for application logs, metrics, and distributed traces.
 */
@RestController
@RequestMapping(ApiConstants.INGEST_BASE_PATH)
public class TelemetryIngestionController {

    private final LogIngestionService logIngestionService;
    private final MetricIngestionService metricIngestionService;
    private final TraceIngestionService traceIngestionService;

    public TelemetryIngestionController(
            LogIngestionService logIngestionService,
            MetricIngestionService metricIngestionService,
            TraceIngestionService traceIngestionService
    ) {
        this.logIngestionService = logIngestionService;
        this.metricIngestionService = metricIngestionService;
        this.traceIngestionService = traceIngestionService;
    }

    @PostMapping(value = "/logs", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<TelemetryIngestionResponse>> ingestLogs(
            @RequestBody(required = false) byte[] rawBody
    ) {
        TelemetryIngestionResponse result = logIngestionService.ingestLogs(rawBody);
        return ResponseEntity.ok(ApiResponse.ok("Telemetry ingestion completed", result));
    }

    @PostMapping(value = "/metrics", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<TelemetryIngestionResponse>> ingestMetrics(
            @RequestBody(required = false) byte[] rawBody
    ) {
        TelemetryIngestionResponse result = metricIngestionService.ingestMetrics(rawBody);
        return ResponseEntity.ok(ApiResponse.ok("Telemetry ingestion completed", result));
    }

    @PostMapping(value = "/traces", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<TelemetryIngestionResponse>> ingestTraces(
            @RequestBody(required = false) byte[] rawBody
    ) {
        TelemetryIngestionResponse result = traceIngestionService.ingestTraces(rawBody);
        return ResponseEntity.ok(ApiResponse.ok("Telemetry ingestion completed", result));
    }
}

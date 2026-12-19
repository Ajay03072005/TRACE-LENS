package com.tracelens.controller.processing;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.commons.util.PaginationUtils;
import com.tracelens.entity.processing.ProcessingStatus;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.processing.ProcessingErrorResponse;
import com.tracelens.response.processing.ProcessingRecordResponse;
import com.tracelens.response.processing.ProcessingStatusDetailResponse;
import com.tracelens.response.processing.ProcessingSummaryResponse;
import com.tracelens.service.processing.ProcessingQueryService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Organization-isolated monitoring endpoints for telemetry processing status, records, and failures.
 */
@RestController
@RequestMapping(ApiConstants.PROCESSING_BASE_PATH)
@PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
public class TelemetryProcessingController {

    private final ProcessingQueryService processingQueryService;

    public TelemetryProcessingController(ProcessingQueryService processingQueryService) {
        this.processingQueryService = processingQueryService;
    }

    @GetMapping("/status/{id}")
    public ResponseEntity<ApiResponse<ProcessingStatusDetailResponse>> getProcessingStatus(
            @PathVariable UUID id
    ) {
        ProcessingStatusDetailResponse detail = processingQueryService.getProcessingStatus(id);
        return ResponseEntity.ok(ApiResponse.ok("Processing record status retrieved", detail));
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<ProcessingSummaryResponse>> getSummary(
            @RequestParam(required = false) UUID applicationId
    ) {
        ProcessingSummaryResponse summary = processingQueryService.getSummary(applicationId);
        return ResponseEntity.ok(ApiResponse.ok("Processing summary retrieved", summary));
    }

    @GetMapping("/errors")
    public ResponseEntity<ApiResponse<PagedResponse<ProcessingErrorResponse>>> getErrors(
            @RequestParam(required = false) UUID applicationId,
            @RequestParam(required = false) TelemetryType telemetryType,
            @RequestParam(required = false) ProcessingStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Pageable pageable = PaginationUtils.toPageable(
                page, size, Sort.by(Sort.Direction.DESC, "updatedAt"));
        PagedResponse<ProcessingErrorResponse> result = processingQueryService.getErrors(
                applicationId, telemetryType, status, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Processing errors retrieved", result));
    }

    @GetMapping("/records")
    public ResponseEntity<ApiResponse<PagedResponse<ProcessingRecordResponse>>> getRecords(
            @RequestParam(required = false) UUID applicationId,
            @RequestParam(required = false) TelemetryType telemetryType,
            @RequestParam(required = false) ProcessingStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Pageable pageable = PaginationUtils.toPageable(
                page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        PagedResponse<ProcessingRecordResponse> result = processingQueryService.getRecords(
                applicationId, telemetryType, status, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Processing records retrieved", result));
    }
}

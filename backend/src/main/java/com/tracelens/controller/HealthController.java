package com.tracelens.controller;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.HealthResponse;
import com.tracelens.service.HealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes the versioned REST health-check endpoint for platform readiness checks.
 */
@RestController
@RequestMapping(ApiConstants.HEALTH_PATH)
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<HealthResponse>> health() {
        HealthResponse status = healthService.checkHealth();
        HttpStatus httpStatus = "UP".equals(status.status())
                ? HttpStatus.OK
                : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus)
                .body(ApiResponse.ok("Health check completed", status));
    }
}

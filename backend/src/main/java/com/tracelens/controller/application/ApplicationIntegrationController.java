package com.tracelens.controller.application;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.request.application.CreateIntegrationRequest;
import com.tracelens.request.application.UpdateIntegrationRequest;
import com.tracelens.request.application.UpdateIntegrationStatusRequest;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.application.IntegrationResponse;
import com.tracelens.service.application.IntegrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * REST endpoints for application telemetry integration configuration and status management.
 */
@RestController
@RequestMapping(ApiConstants.APPLICATIONS_BASE_PATH + "/{id}/integrations")
public class ApplicationIntegrationController {

    private final IntegrationService integrationService;

    public ApplicationIntegrationController(IntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<IntegrationResponse>> createIntegration(
            @PathVariable("id") UUID applicationId,
            @Valid @RequestBody CreateIntegrationRequest request
    ) {
        IntegrationResponse created = integrationService.createIntegration(applicationId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Integration configured", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
    public ResponseEntity<ApiResponse<PagedResponse<IntegrationResponse>>> listIntegrations(
            @PathVariable("id") UUID applicationId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Integrations retrieved",
                integrationService.listIntegrations(applicationId, page, size)
        ));
    }

    @GetMapping("/{integrationId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
    public ResponseEntity<ApiResponse<IntegrationResponse>> getIntegration(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID integrationId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Integration retrieved",
                integrationService.getIntegration(applicationId, integrationId)
        ));
    }

    @PutMapping("/{integrationId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<IntegrationResponse>> updateIntegration(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID integrationId,
            @Valid @RequestBody UpdateIntegrationRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Integration updated",
                integrationService.updateIntegration(applicationId, integrationId, request)
        ));
    }

    @PatchMapping("/{integrationId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<IntegrationResponse>> updateIntegrationStatus(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID integrationId,
            @Valid @RequestBody UpdateIntegrationStatusRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Integration status updated",
                integrationService.updateIntegrationStatus(applicationId, integrationId, request)
        ));
    }

    @DeleteMapping("/{integrationId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteIntegration(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID integrationId
    ) {
        integrationService.deleteIntegration(applicationId, integrationId);
        return ResponseEntity.ok(ApiResponse.ok("Integration removed", null));
    }
}

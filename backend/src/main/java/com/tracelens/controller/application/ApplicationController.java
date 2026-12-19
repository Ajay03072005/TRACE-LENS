package com.tracelens.controller.application;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.request.application.CreateApplicationRequest;
import com.tracelens.request.application.UpdateApplicationRequest;
import com.tracelens.request.application.UpdateApplicationStatusRequest;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.PagedResponse;
import com.tracelens.response.application.ApplicationActivityResponse;
import com.tracelens.response.application.ApplicationHealthResponse;
import com.tracelens.response.application.ApplicationResponse;
import com.tracelens.service.application.ApplicationService;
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
 * REST endpoints for organization-scoped application registration, lifecycle management, health, and activity.
 */
@RestController
@RequestMapping(ApiConstants.APPLICATIONS_BASE_PATH)
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ApplicationResponse>> createApplication(
            @Valid @RequestBody CreateApplicationRequest request
    ) {
        ApplicationResponse created = applicationService.createApplication(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Application registered successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
    public ResponseEntity<ApiResponse<PagedResponse<ApplicationResponse>>> listApplications(
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) EnvironmentType environment,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Applications retrieved",
                applicationService.listApplications(status, environment, search, page, size)
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
    public ResponseEntity<ApiResponse<ApplicationResponse>> getApplication(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Application retrieved",
                applicationService.getApplication(id)
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ApplicationResponse>> updateApplication(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateApplicationRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Application updated",
                applicationService.updateApplication(id, request)
        ));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ApplicationResponse>> updateApplicationStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateApplicationStatusRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Application status updated",
                applicationService.updateApplicationStatus(id, request)
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ApplicationResponse>> deleteApplication(@PathVariable UUID id) {
        ApplicationResponse archived = applicationService.deleteOrArchiveApplication(id);
        String message = archived != null
                ? "Application archived because historical keys or integrations exist"
                : "Application deleted";
        return ResponseEntity.ok(ApiResponse.ok(message, archived));
    }

    @GetMapping("/{id}/health")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
    public ResponseEntity<ApiResponse<ApplicationHealthResponse>> getApplicationHealth(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Application health evaluated",
                applicationService.getApplicationHealth(id)
        ));
    }

    @GetMapping("/{id}/activity")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER', 'VIEWER')")
    public ResponseEntity<ApiResponse<ApplicationActivityResponse>> getApplicationActivity(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Application activity retrieved",
                applicationService.getApplicationActivity(id)
        ));
    }
}

package com.tracelens.controller.application;

import com.tracelens.commons.constants.ApiConstants;
import com.tracelens.request.application.CreateApiKeyRequest;
import com.tracelens.request.application.RotateApiKeyRequest;
import com.tracelens.response.ApiResponse;
import com.tracelens.response.application.ApplicationApiKeyCreatedResponse;
import com.tracelens.response.application.ApplicationApiKeyResponse;
import com.tracelens.service.application.ApplicationApiKeyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for generating, listing (masked), rotating, and revoking application API keys.
 */
@RestController
@RequestMapping(ApiConstants.APPLICATIONS_BASE_PATH + "/{id}/api-keys")
public class ApplicationApiKeyController {

    private final ApplicationApiKeyService apiKeyService;

    public ApplicationApiKeyController(ApplicationApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ApplicationApiKeyCreatedResponse>> generateApiKey(
            @PathVariable("id") UUID applicationId,
            @Valid @RequestBody CreateApiKeyRequest request
    ) {
        ApplicationApiKeyCreatedResponse created = apiKeyService.generateApiKey(applicationId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("API key generated. Store it securely; it will not be shown again.", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER')")
    public ResponseEntity<ApiResponse<List<ApplicationApiKeyResponse>>> listApiKeys(
            @PathVariable("id") UUID applicationId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "API keys retrieved",
                apiKeyService.listApiKeys(applicationId)
        ));
    }

    @GetMapping("/{keyId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENGINEER')")
    public ResponseEntity<ApiResponse<ApplicationApiKeyResponse>> getApiKey(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID keyId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "API key retrieved",
                apiKeyService.getApiKey(applicationId, keyId)
        ));
    }

    @PostMapping("/{keyId}/rotate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ApplicationApiKeyCreatedResponse>> rotateApiKey(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID keyId,
            @Valid @RequestBody(required = false) RotateApiKeyRequest request
    ) {
        ApplicationApiKeyCreatedResponse rotated = apiKeyService.rotateApiKey(applicationId, keyId, request);
        return ResponseEntity.ok(ApiResponse.ok(
                "API key rotated and previous key revoked. Store the new key securely; it will not be shown again.",
                rotated
        ));
    }

    @DeleteMapping("/{keyId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> revokeApiKey(
            @PathVariable("id") UUID applicationId,
            @PathVariable UUID keyId
    ) {
        apiKeyService.revokeApiKey(applicationId, keyId);
        return ResponseEntity.ok(ApiResponse.ok("API key revoked", null));
    }
}

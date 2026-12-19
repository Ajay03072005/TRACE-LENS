package com.tracelens.service.ingestion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.PayloadTooLargeException;
import com.tracelens.commons.exception.UnauthorizedException;
import com.tracelens.response.ingestion.IngestionRecordError;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shared payload parsing, size bounding, record validation, and tenant enforcement for ingestion services.
 */
@Component
public class TelemetryIngestionSupport {

    private static final int MAX_MAP_ENTRIES = 32;
    private static final int MAX_MAP_SERIALIZED_BYTES = 16_384;
    private static final long MAX_FUTURE_SKEW_MINUTES = 15;

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final IngestionRateLimiterService rateLimiterService;
    private final int maxBatchSize;
    private final int maxPayloadBytes;

    public TelemetryIngestionSupport(
            ObjectMapper objectMapper,
            Validator validator,
            IngestionRateLimiterService rateLimiterService,
            AppProperties appProperties
    ) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.rateLimiterService = rateLimiterService;
        this.maxBatchSize = appProperties.ingestion().maxBatchSize();
        this.maxPayloadBytes = appProperties.ingestion().maxPayloadBytes();
    }

    public ApplicationApiKeyContext requireApiKeyContextAndCheckRateLimit() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()
                || !(auth.getPrincipal() instanceof ApplicationApiKeyContext context)) {
            throw new UnauthorizedException("Valid application API key required");
        }
        rateLimiterService.checkAndConsume(context.keyId());
        return context;
    }

    public List<JsonNode> parseBatchNodes(byte[] rawBody, String primaryWrapperField) {
        if (rawBody == null || rawBody.length == 0) {
            throw new BadRequestException("Telemetry payload must not be empty");
        }
        if (rawBody.length > maxPayloadBytes) {
            throw new PayloadTooLargeException(
                    "Payload size exceeds maximum allowed " + maxPayloadBytes + " bytes");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (IOException ex) {
            throw new BadRequestException("Malformed JSON telemetry payload");
        }

        if (root == null || root.isNull()) {
            throw new BadRequestException("Telemetry payload must not be empty");
        }

        List<JsonNode> nodes = new ArrayList<>();
        if (root.isArray()) {
            root.forEach(nodes::add);
        } else if (root.isObject()) {
            JsonNode wrapper = root.has(primaryWrapperField)
                    ? root.get(primaryWrapperField)
                    : root.get("events");
            if (wrapper != null) {
                if (!wrapper.isArray()) {
                    throw new BadRequestException("Batch wrapper field must be a JSON array");
                }
                wrapper.forEach(nodes::add);
            } else {
                nodes.add(root);
            }
        } else {
            throw new BadRequestException("Telemetry payload must be a JSON object or array");
        }

        if (nodes.isEmpty()) {
            throw new BadRequestException("At least one telemetry record is required");
        }
        if (nodes.size() > maxBatchSize) {
            throw new PayloadTooLargeException(
                    "Batch size " + nodes.size() + " exceeds maximum allowed " + maxBatchSize);
        }
        return nodes;
    }

    public <T> T deserializeAndValidate(
            JsonNode node,
            int index,
            Class<T> dtoClass,
            List<IngestionRecordError> errors
    ) {
        if (node == null || !node.isObject()) {
            errors.add(new IngestionRecordError(index, null, null, "Record must be a JSON object"));
            return null;
        }

        T dto;
        try {
            dto = objectMapper.treeToValue(node, dtoClass);
        } catch (JsonProcessingException ex) {
            errors.add(new IngestionRecordError(index, null, null, "Invalid record format or field value"));
            return null;
        }

        Set<ConstraintViolation<T>> violations = validator.validate(dto);
        if (!violations.isEmpty()) {
            ConstraintViolation<T> first = violations.iterator().next();
            errors.add(new IngestionRecordError(
                    index,
                    null,
                    first.getPropertyPath().toString(),
                    first.getMessage()
            ));
            return null;
        }
        return dto;
    }

    public void enforceApplicationOwnership(UUID recordAppId, ApplicationApiKeyContext context) {
        if (!context.applicationId().equals(recordAppId)) {
            throw new ForbiddenException("API key is not authorized to ingest telemetry for application " + recordAppId);
        }
    }

    public boolean isTimestampWithinAllowedFutureSkew(Instant timestamp) {
        return !timestamp.isAfter(Instant.now().plus(MAX_FUTURE_SKEW_MINUTES, ChronoUnit.MINUTES));
    }

    public Map<String, Object> validateAndCopyMap(
            Map<String, Object> raw,
            int index,
            String identifier,
            String fieldName,
            List<IngestionRecordError> errors
    ) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        if (raw.size() > MAX_MAP_ENTRIES) {
            errors.add(new IngestionRecordError(
                    index, identifier, fieldName,
                    fieldName + " exceeds maximum of " + MAX_MAP_ENTRIES + " entries"
            ));
            return Map.of();
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            if (entry.getKey() != null && !entry.getKey().isBlank()) {
                copy.put(entry.getKey().trim(), entry.getValue());
            }
        }
        try {
            byte[] serialized = objectMapper.writeValueAsBytes(copy);
            if (serialized.length > MAX_MAP_SERIALIZED_BYTES) {
                errors.add(new IngestionRecordError(
                        index, identifier, fieldName,
                        fieldName + " exceeds maximum serialized size of " + MAX_MAP_SERIALIZED_BYTES + " bytes"
                ));
                return Map.of();
            }
        } catch (JsonProcessingException ex) {
            errors.add(new IngestionRecordError(index, identifier, fieldName, "Invalid " + fieldName + " payload"));
            return Map.of();
        }
        if (copy.isEmpty()) {
            return null;
        }
        return copy;
    }

    public String normalizeOptionalId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

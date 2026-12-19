package com.tracelens.service.ingestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.BadRequestException;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.commons.exception.PayloadTooLargeException;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.LogLevel;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.telemetry.TelemetryLogRepository;
import com.tracelens.response.ingestion.TelemetryIngestionResponse;
import com.tracelens.security.apikey.ApiKeyAuthenticationToken;
import com.tracelens.security.apikey.ApplicationApiKeyContext;
import com.tracelens.service.processing.TelemetryProcessingService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LogIngestionServiceTest {

    @Mock
    private TelemetryLogRepository logRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private TelemetryProcessingService processingService;

    private LogIngestionService service;
    private UUID appId;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        AppProperties props = new AppProperties(
                null,
                null,
                null,
                new AppProperties.Ingestion(3, 4096, 100, 60)
        );
        TelemetryIngestionSupport support = new TelemetryIngestionSupport(
                mapper,
                validator,
                new IngestionRateLimiterService(props),
                props
        );
        service = new LogIngestionService(logRepository, applicationRepository, support, processingService);

        appId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        ApplicationApiKeyContext ctx = new ApplicationApiKeyContext(
                UUID.randomUUID(), appId, orgId, "checkout-api", EnvironmentType.PRODUCTION, "tl_live_123456");
        SecurityContextHolder.getContext().setAuthentication(new ApiKeyAuthenticationToken(ctx));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ingestsValidSingleLogEventAndUpdatesLastIngestedAt() {
        when(logRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        String json = """
                {
                  "timestamp": "2026-12-19T12:00:00Z",
                  "level": "ERROR",
                  "message": "Payment timeout after 3000ms",
                  "loggerName": "com.acme.CheckoutController",
                  "serviceName": "checkout-api",
                  "environment": "PRODUCTION",
                  "applicationId": "%s",
                  "traceId": "tr_abc123",
                  "metadata": { "httpStatus": 504 }
                }
                """.formatted(appId);

        TelemetryIngestionResponse result = service.ingestLogs(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(1);
        assertThat(result.accepted()).isEqualTo(1);
        assertThat(result.rejected()).isZero();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TelemetryLog>> captor = ArgumentCaptor.forClass(List.class);
        verify(logRepository).saveAll(captor.capture());
        TelemetryLog saved = captor.getValue().get(0);
        assertThat(saved.getOrganizationId()).isEqualTo(orgId);
        assertThat(saved.getLevel()).isEqualTo(LogLevel.ERROR);
        assertThat(saved.getMetadata()).containsEntry("httpStatus", 504);
        verify(applicationRepository).updateLastIngestedAt(eq(appId), any(Instant.class));
    }

    @Test
    void handlesPartialBatchFailuresWithoutRejectingValidLogs() {
        when(logRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        String json = """
                {
                  "logs": [
                    {
                      "timestamp": "2026-12-19T12:00:00Z",
                      "level": "INFO",
                      "message": "Order created",
                      "loggerName": "com.acme.OrderService",
                      "serviceName": "checkout-api",
                      "environment": "PRODUCTION",
                      "applicationId": "%s"
                    },
                    {
                      "timestamp": "2026-12-19T12:00:01Z",
                      "level": "INVALID_LEVEL",
                      "message": "",
                      "loggerName": "com.acme.OrderService",
                      "serviceName": "checkout-api",
                      "environment": "PRODUCTION",
                      "applicationId": "%s"
                    }
                  ]
                }
                """.formatted(appId, appId);

        TelemetryIngestionResponse result = service.ingestLogs(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(2);
        assertThat(result.accepted()).isEqualTo(1);
        assertThat(result.rejected()).isEqualTo(1);
        assertThat(result.errors()).hasSize(1);
    }

    @Test
    void preventsCrossOrganizationOrCrossApplicationIngestion() {
        UUID otherAppId = UUID.randomUUID();
        String json = """
                {
                  "timestamp": "2026-12-19T12:00:00Z",
                  "level": "WARN",
                  "message": "Cross tenant attempt",
                  "loggerName": "com.other.Service",
                  "serviceName": "other-api",
                  "environment": "PRODUCTION",
                  "applicationId": "%s"
                }
                """.formatted(otherAppId);

        assertThatThrownBy(() -> service.ingestLogs(json.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ForbiddenException.class);
        verify(logRepository, never()).saveAll(any());
    }

    @Test
    void rejectsOversizedPayloadAndOversizedBatch() {
        byte[] huge = ("{\"a\":\"" + "x".repeat(5000) + "\"}").getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.ingestLogs(huge))
                .isInstanceOf(PayloadTooLargeException.class);

        String batchOfFour = """
                [
                  {"timestamp":"2026-12-19T12:00:00Z","level":"INFO","message":"1","loggerName":"L","serviceName":"S","environment":"PRODUCTION","applicationId":"%s"},
                  {"timestamp":"2026-12-19T12:00:00Z","level":"INFO","message":"2","loggerName":"L","serviceName":"S","environment":"PRODUCTION","applicationId":"%s"},
                  {"timestamp":"2026-12-19T12:00:00Z","level":"INFO","message":"3","loggerName":"L","serviceName":"S","environment":"PRODUCTION","applicationId":"%s"},
                  {"timestamp":"2026-12-19T12:00:00Z","level":"INFO","message":"4","loggerName":"L","serviceName":"S","environment":"PRODUCTION","applicationId":"%s"}
                ]
                """.formatted(appId, appId, appId, appId);
        assertThatThrownBy(() -> service.ingestLogs(batchOfFour.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(PayloadTooLargeException.class);
    }

    @Test
    void rejectsMalformedJson() {
        assertThatThrownBy(() -> service.ingestLogs("{bad json".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(BadRequestException.class);
    }
}

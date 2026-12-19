package com.tracelens.service.ingestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tracelens.commons.config.AppProperties;
import com.tracelens.commons.exception.ForbiddenException;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.MetricType;
import com.tracelens.entity.telemetry.TelemetryMetric;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.telemetry.TelemetryMetricRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MetricIngestionServiceTest {

    @Mock
    private TelemetryMetricRepository metricRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private TelemetryProcessingService processingService;

    private MetricIngestionService service;
    private UUID appId;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        AppProperties props = new AppProperties(
                null, null, null,
                new AppProperties.Ingestion(50, 65536, 100, 60)
        );
        TelemetryIngestionSupport support = new TelemetryIngestionSupport(
                mapper, validator, new IngestionRateLimiterService(props), props);
        service = new MetricIngestionService(metricRepository, applicationRepository, support, processingService);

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
    void ingestsValidMetricsAndRecordsLabels() {
        when(metricRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        String json = """
                {
                  "metrics": [
                    {
                      "metricName": "http.server.requests",
                      "metricType": "COUNTER",
                      "value": 42.0,
                      "timestamp": "2026-12-19T12:00:00Z",
                      "unit": "count",
                      "serviceName": "checkout-api",
                      "environment": "PRODUCTION",
                      "applicationId": "%s",
                      "labels": { "method": "POST", "status": "200" }
                    },
                    {
                      "metricName": "jvm.memory.used",
                      "metricType": "GAUGE",
                      "value": 512.5,
                      "timestamp": "2026-12-19T12:00:00Z",
                      "unit": "MB",
                      "serviceName": "checkout-api",
                      "environment": "PRODUCTION",
                      "applicationId": "%s"
                    }
                  ]
                }
                """.formatted(appId, appId);

        TelemetryIngestionResponse result = service.ingestMetrics(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(2);
        assertThat(result.accepted()).isEqualTo(2);
        assertThat(result.rejected()).isZero();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TelemetryMetric>> captor = ArgumentCaptor.forClass(List.class);
        verify(metricRepository).saveAll(captor.capture());
        assertThat(captor.getValue().get(0).getMetricType()).isEqualTo(MetricType.COUNTER);
        assertThat(captor.getValue().get(0).getOrganizationId()).isEqualTo(orgId);
        verify(applicationRepository).updateLastIngestedAt(eq(appId), any(Instant.class));
    }

    @Test
    void rejectsInvalidMetricNameOrTypeWhileAcceptingValidRecords() {
        when(metricRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        String json = """
                [
                  {
                    "metricName": "123_invalid_start",
                    "metricType": "COUNTER",
                    "value": 10.0,
                    "timestamp": "2026-12-19T12:00:00Z",
                    "serviceName": "checkout-api",
                    "environment": "PRODUCTION",
                    "applicationId": "%s"
                  },
                  {
                    "metricName": "checkout.latency.p95",
                    "metricType": "HISTOGRAM",
                    "value": 284.0,
                    "timestamp": "2026-12-19T12:00:00Z",
                    "serviceName": "checkout-api",
                    "environment": "PRODUCTION",
                    "applicationId": "%s"
                  }
                ]
                """.formatted(appId, appId);

        TelemetryIngestionResponse result = service.ingestMetrics(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(2);
        assertThat(result.accepted()).isEqualTo(1);
        assertThat(result.rejected()).isEqualTo(1);
        assertThat(result.errors().get(0).field()).isEqualTo("metricName");
    }

    @Test
    void rejectsCrossOrganizationMetricApplicationId() {
        String json = """
                {
                  "metricName": "cpu.usage",
                  "metricType": "GAUGE",
                  "value": 0.5,
                  "timestamp": "2026-12-19T12:00:00Z",
                  "serviceName": "other",
                  "environment": "PRODUCTION",
                  "applicationId": "%s"
                }
                """.formatted(UUID.randomUUID());

        assertThatThrownBy(() -> service.ingestMetrics(json.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ForbiddenException.class);
    }
}

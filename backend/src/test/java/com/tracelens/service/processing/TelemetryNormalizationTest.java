package com.tracelens.service.processing;

import com.tracelens.commons.config.ProcessingProperties;
import com.tracelens.entity.application.Application;
import com.tracelens.entity.application.ApplicationStatus;
import com.tracelens.entity.application.ApplicationType;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.auth.Organization;
import com.tracelens.entity.processing.NormalizedLog;
import com.tracelens.entity.processing.NormalizedMetric;
import com.tracelens.entity.processing.NormalizedTrace;
import com.tracelens.entity.processing.TelemetryProcessingRecord;
import com.tracelens.entity.processing.TelemetryType;
import com.tracelens.entity.telemetry.LogLevel;
import com.tracelens.entity.telemetry.MetricType;
import com.tracelens.entity.telemetry.SpanStatus;
import com.tracelens.entity.telemetry.TelemetryLog;
import com.tracelens.entity.telemetry.TelemetryMetric;
import com.tracelens.entity.telemetry.TelemetrySpan;
import com.tracelens.entity.telemetry.TelemetryTrace;
import com.tracelens.repository.application.ApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TelemetryNormalizationTest {

    @Mock
    private ApplicationRepository applicationRepository;

    private TelemetryValidationService validationService;
    private TelemetryEnrichmentService enrichmentService;
    private LogNormalizationService logNormalizationService;
    private MetricNormalizationService metricNormalizationService;
    private TraceNormalizationService traceNormalizationService;

    private UUID orgId;
    private UUID appId;
    private TelemetryEnrichmentService.EnrichedApplicationContext enrichedContext;

    @BeforeEach
    void setUp() throws Exception {
        ProcessingProperties properties = ProcessingProperties.defaults();
        validationService = new TelemetryValidationService(properties);
        enrichmentService = new TelemetryEnrichmentService(applicationRepository);
        logNormalizationService = new LogNormalizationService(validationService, enrichmentService);
        metricNormalizationService = new MetricNormalizationService(validationService, enrichmentService);
        traceNormalizationService = new TraceNormalizationService(validationService, enrichmentService);

        orgId = UUID.randomUUID();
        appId = UUID.randomUUID();
        enrichedContext = new TelemetryEnrichmentService.EnrichedApplicationContext(
                orgId,
                appId,
                "checkout-api",
                EnvironmentType.PRODUCTION,
                ApplicationType.BACKEND_SERVICE,
                "Java 17 / Spring Boot",
                TelemetryEnrichmentService.DEFAULT_INGESTION_SOURCE
        );
    }

    @Test
    void normalizesLogSeveritiesPreservesMessageAndEnrichesMetadata() throws Exception {
        assertThat(logNormalizationService.normalizeSeverity("error")).isEqualTo(LogLevel.ERROR);
        assertThat(logNormalizationService.normalizeSeverity("SEVERE")).isEqualTo(LogLevel.ERROR);
        assertThat(logNormalizationService.normalizeSeverity("FATAL")).isEqualTo(LogLevel.FATAL);
        assertThat(logNormalizationService.normalizeSeverity("CRITICAL")).isEqualTo(LogLevel.FATAL);
        assertThat(logNormalizationService.normalizeSeverity("warning")).isEqualTo(LogLevel.WARN);
        assertThat(logNormalizationService.normalizeSeverity("VERBOSE")).isEqualTo(LogLevel.TRACE);

        assertThatThrownBy(() -> logNormalizationService.normalizeSeverity("UNKNOWN_LEVEL"))
                .isInstanceOf(TelemetryRejectionException.class)
                .hasMessageContaining("Unsupported log severity");

        Instant rawTs = Instant.parse("2026-12-19T12:00:00Z");
        Instant processedAt = rawTs.plusSeconds(5);
        TelemetryLog rawLog = new TelemetryLog(
                appId,
                orgId,
                rawTs,
                LogLevel.ERROR,
                "Payment gateway timeout; SELECT * FROM payments; rm -rf /",
                "com.acme.CheckoutController",
                "Checkout_API Service",
                EnvironmentType.PRODUCTION,
                "tr_123",
                "sp_456",
                Map.of("originalSeverity", "SEVERE", "httpStatus", 504, "tracelens", "spoofed")
        );
        setField(rawLog, "id", UUID.randomUUID());

        TelemetryProcessingRecord processingRecord = new TelemetryProcessingRecord(
                orgId, appId, TelemetryType.LOG, rawLog.getId());
        setField(processingRecord, "id", UUID.randomUUID());

        NormalizedLog normalized = logNormalizationService.normalize(
                processingRecord, rawLog, enrichedContext, processedAt);

        assertThat(normalized.getOriginalLevel()).isEqualTo("SEVERE");
        assertThat(normalized.getNormalizedLevel()).isEqualTo(LogLevel.ERROR);
        assertThat(normalized.getNormalizedServiceName()).isEqualTo("checkout-api-service");
        assertThat(normalized.getMessage()).isEqualTo("Payment gateway timeout; SELECT * FROM payments; rm -rf /");
        assertThat(normalized.getEnrichedMetadata()).containsEntry("httpStatus", 504);
        @SuppressWarnings("unchecked")
        Map<String, Object> tlMeta = (Map<String, Object>) normalized.getEnrichedMetadata().get("tracelens");
        assertThat(tlMeta)
                .containsEntry("applicationName", "checkout-api")
                .containsEntry("organizationId", orgId.toString())
                .containsEntry("ingestionSource", "REST_API");
    }

    @Test
    void normalizesIsoOffsetTimestampsIntoUtcAndRejectsFutureSkew() {
        Instant referenceNow = Instant.parse("2026-12-19T12:00:00Z");
        Instant utc = validationService.parseIsoTimestampToUtc(
                "2026-12-19T17:30:00+05:30", "eventTimestamp", referenceNow);
        assertThat(utc).isEqualTo(Instant.parse("2026-12-19T12:00:00Z"));

        assertThatThrownBy(() -> validationService.parseIsoTimestampToUtc(
                "2026-12-19T12:15:00Z", "eventTimestamp", referenceNow))
                .isInstanceOf(TelemetryRejectionException.class)
                .hasMessageContaining("future clock skew");
    }

    @Test
    void normalizesMetricUnitsWhilePreservingOriginalsAndRejectsMalformedCounters() throws Exception {
        Instant now = Instant.parse("2026-12-19T12:00:00Z");
        TelemetryMetric rawDuration = new TelemetryMetric(
                appId, orgId, "HTTP.Server_Duration", MetricType.HISTOGRAM,
                2.5, now, "seconds", "Checkout_API", EnvironmentType.PRODUCTION, Map.of("route", "/pay")
        );
        setField(rawDuration, "id", UUID.randomUUID());

        TelemetryProcessingRecord processingRecord = new TelemetryProcessingRecord(
                orgId, appId, TelemetryType.METRIC, rawDuration.getId());
        setField(processingRecord, "id", UUID.randomUUID());

        NormalizedMetric normalized = metricNormalizationService.normalize(
                processingRecord, rawDuration, enrichedContext, now.plusSeconds(1));

        assertThat(normalized.getOriginalName()).isEqualTo("HTTP.Server_Duration");
        assertThat(normalized.getNormalizedName()).isEqualTo("http.server_duration");
        assertThat(normalized.getOriginalValue()).isEqualTo(2.5);
        assertThat(normalized.getOriginalUnit()).isEqualTo("seconds");
        assertThat(normalized.getNormalizedValue()).isEqualTo(2500.0);
        assertThat(normalized.getNormalizedUnit()).isEqualTo("ms");

        MetricNormalizationService.NormalizedQuantity bytes =
                metricNormalizationService.normalizeUnit(2.0, "MiB");
        assertThat(bytes.value()).isEqualTo(2_097_152.0);
        assertThat(bytes.unit()).isEqualTo("bytes");

        TelemetryMetric negativeCounter = new TelemetryMetric(
                appId, orgId, "http.requests", MetricType.COUNTER,
                -5.0, now, "count", "checkout-api", EnvironmentType.PRODUCTION, null
        );
        assertThatThrownBy(() -> validationService.validateMetric(negativeCounter, now))
                .isInstanceOf(TelemetryRejectionException.class)
                .hasMessageContaining("COUNTER metricValue must not be negative");
    }

    @Test
    void normalizesTracesAndSpansAndValidatesDurationConsistency() throws Exception {
        Instant start = Instant.parse("2026-12-19T12:00:00.000Z");
        Instant end = Instant.parse("2026-12-19T12:00:00.250Z");

        TelemetryTrace rawTrace = new TelemetryTrace(
                appId, orgId, "tr_888", "checkout-api", "POST /orders", start, end, 250L, SpanStatus.ERROR);
        setField(rawTrace, "id", UUID.randomUUID());

        TelemetrySpan rawSpan = new TelemetrySpan(
                rawTrace, appId, orgId, "tr_888", "sp_root", null,
                "POST   /api/v1/orders", "Checkout Service", start, end, 250L,
                SpanStatus.ERROR, Map.of("originalStatus", "FAIL", "http.status_code", 502)
        );
        setField(rawSpan, "id", UUID.randomUUID());

        TelemetryProcessingRecord processingRecord = new TelemetryProcessingRecord(
                orgId, appId, TelemetryType.SPAN, rawSpan.getId());
        setField(processingRecord, "id", UUID.randomUUID());

        NormalizedTrace normalized = traceNormalizationService.normalize(
                processingRecord, rawSpan, enrichedContext, end.plusSeconds(1));

        assertThat(normalized.getRawTraceId()).isEqualTo(rawTrace.getId());
        assertThat(normalized.getRawSpanId()).isEqualTo(rawSpan.getId());
        assertThat(normalized.getNormalizedOperationName()).isEqualTo("POST /api/v1/orders");
        assertThat(normalized.getNormalizedServiceName()).isEqualTo("checkout-service");
        assertThat(normalized.getNormalizedDurationMs()).isEqualTo(250L);
        assertThat(normalized.getOriginalStatus()).isEqualTo("FAIL");
        assertThat(normalized.getNormalizedStatus()).isEqualTo(SpanStatus.ERROR);
        assertThat(normalized.getEnrichedAttributes()).containsEntry("http.status_code", 502);

        TelemetrySpan badDurationSpan = new TelemetrySpan(
                rawTrace, appId, orgId, "tr_888", "sp_bad", "sp_root",
                "GET /health", "checkout", start, end, 99_000L, SpanStatus.OK, null
        );
        assertThatThrownBy(() -> validationService.validateSpan(badDurationSpan, end))
                .isInstanceOf(TelemetryRejectionException.class)
                .hasMessageContaining("durationMs is inconsistent");
    }

    @Test
    void enrichmentRejectsCrossOrganizationApplicationMismatch() throws Exception {
        Organization org = new Organization("Acme");
        setField(org, "id", orgId);
        Application app = new Application(
                org, "checkout-api", "Core API", ApplicationType.BACKEND_SERVICE,
                "Java 17", null, EnvironmentType.PRODUCTION, ApplicationStatus.ACTIVE);
        setField(app, "id", appId);

        when(applicationRepository.findByIdAndOrganizationId(appId, orgId)).thenReturn(Optional.of(app));
        TelemetryEnrichmentService.EnrichedApplicationContext ctx =
                enrichmentService.resolveAndValidateOwnership(orgId, appId, null);
        assertThat(ctx.applicationName()).isEqualTo("checkout-api");
        assertThat(ctx.ingestionSource()).isEqualTo("REST_API");

        UUID otherOrgId = UUID.randomUUID();
        when(applicationRepository.findByIdAndOrganizationId(appId, otherOrgId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> enrichmentService.resolveAndValidateOwnership(otherOrgId, appId, null))
                .isInstanceOf(TelemetryRejectionException.class)
                .hasMessageContaining("does not belong");
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }
}

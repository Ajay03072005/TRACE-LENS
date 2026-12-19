package com.tracelens.service.ingestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tracelens.commons.config.AppProperties;
import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.SpanStatus;
import com.tracelens.entity.telemetry.TelemetrySpan;
import com.tracelens.entity.telemetry.TelemetryTrace;
import com.tracelens.repository.application.ApplicationRepository;
import com.tracelens.repository.telemetry.TelemetrySpanRepository;
import com.tracelens.repository.telemetry.TelemetryTraceRepository;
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
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TraceIngestionServiceTest {

    @Mock
    private TelemetryTraceRepository traceRepository;
    @Mock
    private TelemetrySpanRepository spanRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private TelemetryProcessingService processingService;

    private TraceIngestionService service;
    private UUID appId;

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
        service = new TraceIngestionService(traceRepository, spanRepository, applicationRepository, support, processingService);

        appId = UUID.randomUUID();
        ApplicationApiKeyContext ctx = new ApplicationApiKeyContext(
                UUID.randomUUID(), appId, UUID.randomUUID(), "checkout-api",
                EnvironmentType.PRODUCTION, "tl_live_123456");
        SecurityContextHolder.getContext().setAuthentication(new ApiKeyAuthenticationToken(ctx));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ingestsParentAndChildSpansIntoSharedTrace() {
        when(spanRepository.findExistingSpanKeys(eq(appId), any())).thenReturn(List.of());
        when(traceRepository.findAllByApplicationIdAndTraceIdIn(eq(appId), any())).thenReturn(List.of());
        when(traceRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(spanRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        String json = """
                {
                  "spans": [
                    {
                      "traceId": "tr_8f2a91c4",
                      "spanId": "sp_root",
                      "operationName": "POST /v1/checkout",
                      "serviceName": "api-gateway",
                      "startTime": "2026-12-19T12:00:00.000Z",
                      "endTime": "2026-12-19T12:00:00.842Z",
                      "duration": 842,
                      "status": "OK",
                      "applicationId": "%s"
                    },
                    {
                      "traceId": "tr_8f2a91c4",
                      "spanId": "sp_child_1",
                      "parentSpanId": "sp_root",
                      "operationName": "payment.authorize",
                      "serviceName": "payment-gateway",
                      "startTime": "2026-12-19T12:00:00.200Z",
                      "endTime": "2026-12-19T12:00:00.712Z",
                      "duration": 512,
                      "status": "ERROR",
                      "attributes": { "provider": "stripe" },
                      "applicationId": "%s"
                    }
                  ]
                }
                """.formatted(appId, appId);

        TelemetryIngestionResponse result = service.ingestTraces(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(2);
        assertThat(result.accepted()).isEqualTo(2);
        assertThat(result.rejected()).isZero();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<TelemetryTrace>> traceCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(traceRepository).saveAll(traceCaptor.capture());
        TelemetryTrace savedTrace = traceCaptor.getValue().iterator().next();
        assertThat(savedTrace.getTraceId()).isEqualTo("tr_8f2a91c4");
        assertThat(savedTrace.getRootOperation()).isEqualTo("POST /v1/checkout");
        assertThat(savedTrace.getStatus()).isEqualTo(SpanStatus.ERROR);
        assertThat(savedTrace.getDurationMs()).isEqualTo(842L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TelemetrySpan>> spanCaptor = ArgumentCaptor.forClass(List.class);
        verify(spanRepository).saveAll(spanCaptor.capture());
        assertThat(spanCaptor.getValue()).hasSize(2);
        assertThat(spanCaptor.getValue().get(1).getParentSpanId()).isEqualTo("sp_root");
        verify(applicationRepository).updateLastIngestedAt(eq(appId), any(Instant.class));
    }

    @Test
    void rejectsDuplicateSpansInDatabaseAndWithinSameBatch() {
        when(spanRepository.findExistingSpanKeys(eq(appId), any()))
                .thenReturn(List.<Object[]>of(new Object[]{"tr_dup", "sp_existing"}));
        when(traceRepository.findAllByApplicationIdAndTraceIdIn(eq(appId), any())).thenReturn(List.of());
        when(traceRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(spanRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        String json = """
                {
                  "spans": [
                    {
                      "traceId": "tr_dup",
                      "spanId": "sp_existing",
                      "operationName": "op1",
                      "serviceName": "svc",
                      "startTime": "2026-12-19T12:00:00Z",
                      "endTime": "2026-12-19T12:00:01Z",
                      "duration": 1000,
                      "status": "OK",
                      "applicationId": "%s"
                    },
                    {
                      "traceId": "tr_dup",
                      "spanId": "sp_new",
                      "operationName": "op2",
                      "serviceName": "svc",
                      "startTime": "2026-12-19T12:00:00Z",
                      "endTime": "2026-12-19T12:00:01Z",
                      "duration": 1000,
                      "status": "OK",
                      "applicationId": "%s"
                    },
                    {
                      "traceId": "tr_dup",
                      "spanId": "sp_new",
                      "operationName": "op2-dup-in-batch",
                      "serviceName": "svc",
                      "startTime": "2026-12-19T12:00:00Z",
                      "endTime": "2026-12-19T12:00:01Z",
                      "duration": 1000,
                      "status": "OK",
                      "applicationId": "%s"
                    }
                  ]
                }
                """.formatted(appId, appId, appId);

        TelemetryIngestionResponse result = service.ingestTraces(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(3);
        assertThat(result.accepted()).isEqualTo(1);
        assertThat(result.rejected()).isEqualTo(2);
        assertThat(result.errors()).hasSize(2);
    }

    @Test
    void rejectsSpanWithEndTimeBeforeStartTimeOrSelfParent() {
        String json = """
                [
                  {
                    "traceId": "tr_bad",
                    "spanId": "sp_1",
                    "parentSpanId": "sp_1",
                    "operationName": "op",
                    "serviceName": "svc",
                    "startTime": "2026-12-19T12:00:01Z",
                    "endTime": "2026-12-19T12:00:02Z",
                    "duration": 1000,
                    "status": "OK",
                    "applicationId": "%s"
                  },
                  {
                    "traceId": "tr_bad",
                    "spanId": "sp_2",
                    "operationName": "op",
                    "serviceName": "svc",
                    "startTime": "2026-12-19T12:00:05Z",
                    "endTime": "2026-12-19T12:00:01Z",
                    "duration": 1000,
                    "status": "OK",
                    "applicationId": "%s"
                  }
                ]
                """.formatted(appId, appId);

        TelemetryIngestionResponse result = service.ingestTraces(json.getBytes(StandardCharsets.UTF_8));

        assertThat(result.received()).isEqualTo(2);
        assertThat(result.accepted()).isZero();
        assertThat(result.rejected()).isEqualTo(2);
    }
}

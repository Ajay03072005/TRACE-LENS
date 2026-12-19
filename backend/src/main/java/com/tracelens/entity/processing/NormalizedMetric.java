package com.tracelens.entity.processing;

import com.tracelens.entity.application.EnvironmentType;
import com.tracelens.entity.telemetry.MetricType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Normalized and unit-standardized metric record preserving original numeric values and units.
 */
@Entity
@Table(name = "normalized_metrics")
public class NormalizedMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "processing_record_id", nullable = false, unique = true)
    private UUID processingRecordId;

    @Column(name = "raw_metric_id", nullable = false, unique = true)
    private UUID rawMetricId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "application_name", nullable = false, length = 120)
    private String applicationName;

    @Column(name = "original_name", nullable = false, length = 160)
    private String originalName;

    @Column(name = "normalized_name", nullable = false, length = 160)
    private String normalizedName;

    @Enumerated(EnumType.STRING)
    @Column(name = "metric_type", nullable = false, length = 20)
    private MetricType metricType;

    @Column(name = "original_value", nullable = false)
    private Double originalValue;

    @Column(name = "normalized_value", nullable = false)
    private Double normalizedValue;

    @Column(name = "original_unit", length = 40)
    private String originalUnit;

    @Column(name = "normalized_unit", length = 40)
    private String normalizedUnit;

    @Column(name = "normalized_timestamp_utc", nullable = false)
    private Instant normalizedTimestampUtc;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "normalized_service_name", nullable = false, length = 120)
    private String normalizedServiceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 32)
    private EnvironmentType environment;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "enriched_labels", columnDefinition = "jsonb")
    private Map<String, Object> enrichedLabels;

    @Column(name = "ingestion_source", nullable = false, length = 64)
    private String ingestionSource;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt;

    protected NormalizedMetric() {
    }

    public NormalizedMetric(
            UUID processingRecordId,
            UUID rawMetricId,
            UUID organizationId,
            UUID applicationId,
            String applicationName,
            String originalName,
            String normalizedName,
            MetricType metricType,
            Double originalValue,
            Double normalizedValue,
            String originalUnit,
            String normalizedUnit,
            Instant normalizedTimestampUtc,
            String serviceName,
            String normalizedServiceName,
            EnvironmentType environment,
            Map<String, Object> enrichedLabels,
            String ingestionSource,
            Instant processedAt
    ) {
        this.processingRecordId = processingRecordId;
        this.rawMetricId = rawMetricId;
        this.organizationId = organizationId;
        this.applicationId = applicationId;
        this.applicationName = applicationName;
        this.originalName = originalName;
        this.normalizedName = normalizedName;
        this.metricType = metricType;
        this.originalValue = originalValue;
        this.normalizedValue = normalizedValue;
        this.originalUnit = originalUnit;
        this.normalizedUnit = normalizedUnit;
        this.normalizedTimestampUtc = normalizedTimestampUtc;
        this.serviceName = serviceName;
        this.normalizedServiceName = normalizedServiceName;
        this.environment = environment;
        this.enrichedLabels = enrichedLabels;
        this.ingestionSource = ingestionSource;
        this.processedAt = processedAt;
    }

    @PrePersist
    void onCreate() {
        if (this.processedAt == null) {
            this.processedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getProcessingRecordId() {
        return processingRecordId;
    }

    public UUID getRawMetricId() {
        return rawMetricId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getNormalizedName() {
        return normalizedName;
    }

    public MetricType getMetricType() {
        return metricType;
    }

    public Double getOriginalValue() {
        return originalValue;
    }

    public Double getNormalizedValue() {
        return normalizedValue;
    }

    public String getOriginalUnit() {
        return originalUnit;
    }

    public String getNormalizedUnit() {
        return normalizedUnit;
    }

    public Instant getNormalizedTimestampUtc() {
        return normalizedTimestampUtc;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getNormalizedServiceName() {
        return normalizedServiceName;
    }

    public EnvironmentType getEnvironment() {
        return environment;
    }

    public Map<String, Object> getEnrichedLabels() {
        return enrichedLabels;
    }

    public String getIngestionSource() {
        return ingestionSource;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}

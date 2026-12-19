package com.tracelens.entity.telemetry;

import com.tracelens.entity.application.EnvironmentType;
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
 * Persisted numeric metric sample ingested via the TraceLens ingestion API.
 */
@Entity
@Table(name = "telemetry_metrics")
public class TelemetryMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "metric_name", nullable = false, length = 160)
    private String metricName;

    @Enumerated(EnumType.STRING)
    @Column(name = "metric_type", nullable = false, length = 20)
    private MetricType metricType;

    @Column(name = "metric_value", nullable = false)
    private Double metricValue;

    @Column(name = "metric_timestamp", nullable = false)
    private Instant metricTimestamp;

    @Column(name = "unit", length = 40)
    private String unit;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "environment", nullable = false, length = 32)
    private EnvironmentType environment;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "labels", columnDefinition = "jsonb")
    private Map<String, Object> labels;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt;

    protected TelemetryMetric() {
    }

    public TelemetryMetric(
            UUID applicationId,
            UUID organizationId,
            String metricName,
            MetricType metricType,
            Double metricValue,
            Instant metricTimestamp,
            String unit,
            String serviceName,
            EnvironmentType environment,
            Map<String, Object> labels
    ) {
        this.applicationId = applicationId;
        this.organizationId = organizationId;
        this.metricName = metricName;
        this.metricType = metricType;
        this.metricValue = metricValue;
        this.metricTimestamp = metricTimestamp;
        this.unit = unit;
        this.serviceName = serviceName;
        this.environment = environment;
        this.labels = labels;
    }

    @PrePersist
    void onCreate() {
        if (this.ingestedAt == null) {
            this.ingestedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getMetricName() {
        return metricName;
    }

    public MetricType getMetricType() {
        return metricType;
    }

    public Double getMetricValue() {
        return metricValue;
    }

    public Instant getMetricTimestamp() {
        return metricTimestamp;
    }

    public String getUnit() {
        return unit;
    }

    public String getServiceName() {
        return serviceName;
    }

    public EnvironmentType getEnvironment() {
        return environment;
    }

    public Map<String, Object> getLabels() {
        return labels;
    }

    public Instant getIngestedAt() {
        return ingestedAt;
    }
}

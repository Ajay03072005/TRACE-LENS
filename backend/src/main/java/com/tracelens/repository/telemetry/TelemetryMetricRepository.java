package com.tracelens.repository.telemetry;

import com.tracelens.entity.telemetry.TelemetryMetric;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TelemetryMetricRepository extends JpaRepository<TelemetryMetric, UUID> {
}

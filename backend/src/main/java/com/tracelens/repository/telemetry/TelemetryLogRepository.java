package com.tracelens.repository.telemetry;

import com.tracelens.entity.telemetry.TelemetryLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TelemetryLogRepository extends JpaRepository<TelemetryLog, UUID> {
}

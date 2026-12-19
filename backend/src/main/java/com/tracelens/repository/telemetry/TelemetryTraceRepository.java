package com.tracelens.repository.telemetry;

import com.tracelens.entity.telemetry.TelemetryTrace;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TelemetryTraceRepository extends JpaRepository<TelemetryTrace, UUID> {

    List<TelemetryTrace> findAllByApplicationIdAndTraceIdIn(UUID applicationId, Collection<String> traceIds);
}

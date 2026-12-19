package com.tracelens.repository.telemetry;

import com.tracelens.entity.telemetry.TelemetrySpan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface TelemetrySpanRepository extends JpaRepository<TelemetrySpan, UUID> {

    @Query("""
            SELECT s.traceId, s.spanId
            FROM TelemetrySpan s
            WHERE s.applicationId = :applicationId
              AND s.traceId IN :traceIds
            """)
    List<Object[]> findExistingSpanKeys(
            @Param("applicationId") UUID applicationId,
            @Param("traceIds") Collection<String> traceIds
    );
}

package com.tracelens.repository.telemetry;

import com.tracelens.entity.telemetry.TelemetrySpan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TelemetrySpanRepository extends JpaRepository<TelemetrySpan, UUID> {

    @Query("""
            SELECT s
            FROM TelemetrySpan s
            JOIN FETCH s.trace
            WHERE s.id = :id
            """)
    Optional<TelemetrySpan> findByIdWithTrace(@Param("id") UUID id);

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

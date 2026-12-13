package com.tracelens.service;

import com.tracelens.response.HealthResponse;
import com.tracelens.response.HealthResponse.DependencyStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Map;

/**
 * Verifies core runtime dependencies including PostgreSQL connectivity.
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    private static final int VALIDATION_TIMEOUT_SECONDS = 2;

    private final DataSource dataSource;
    private final String applicationName;

    public HealthService(
            DataSource dataSource,
            @Value("${spring.application.name:tracelens-backend}") String applicationName
    ) {
        this.dataSource = dataSource;
        this.applicationName = applicationName;
    }

    public HealthResponse checkHealth() {
        DependencyStatus dbStatus = checkDatabase();
        String overallStatus = "UP".equals(dbStatus.status()) ? "UP" : "DOWN";
        return new HealthResponse(
                overallStatus,
                applicationName,
                Instant.now(),
                Map.of("database", dbStatus)
        );
    }

    private DependencyStatus checkDatabase() {
        try (Connection connection = dataSource.getConnection()) {
            if (connection.isValid(VALIDATION_TIMEOUT_SECONDS)) {
                String product = connection.getMetaData().getDatabaseProductName();
                return new DependencyStatus("UP", product);
            }
            return new DependencyStatus("DOWN", "Connection validation failed");
        } catch (SQLException ex) {
            log.warn("Database health check failed: {}", ex.getMessage());
            return new DependencyStatus("DOWN", "Database unreachable");
        }
    }
}

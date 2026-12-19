package com.tracelens.commons.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Configures bounded asynchronous worker execution and graceful shutdown for telemetry processing.
 */
@Configuration
@EnableAsync
public class AsyncProcessingConfig {

    public static final String TELEMETRY_PROCESSING_EXECUTOR = "telemetryProcessingExecutor";

    @Bean(name = TELEMETRY_PROCESSING_EXECUTOR)
    public Executor telemetryProcessingExecutor(ProcessingProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.corePoolSize());
        executor.setMaxPoolSize(properties.maxPoolSize());
        executor.setQueueCapacity(properties.queueCapacity());
        executor.setThreadNamePrefix("tl-proc-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(properties.awaitTerminationSeconds());
        executor.initialize();
        return executor;
    }

    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(
            prefix = "tracelens.processing",
            name = "scheduler-enabled",
            havingValue = "true",
            matchIfMissing = true
    )
    static class ProcessingSchedulingConfig {
    }
}

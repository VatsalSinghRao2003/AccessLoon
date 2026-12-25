package com.accesspilot.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Bounded async executor for non-blocking background work (policy indexing, audit fan-out).
 * Bounded queue prevents OOM under traffic bursts (vertical stability).
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "accessPilotExecutor")
    public Executor accessPilotExecutor() {
        ThreadPoolTaskExecutor exec = new ThreadPoolTaskExecutor();
        exec.setCorePoolSize(4);
        exec.setMaxPoolSize(12);
        exec.setQueueCapacity(200);
        exec.setThreadNamePrefix("ap-worker-");
        exec.setWaitForTasksToCompleteOnShutdown(true);
        exec.setAwaitTerminationSeconds(15);
        exec.initialize();
        return exec;
    }
}

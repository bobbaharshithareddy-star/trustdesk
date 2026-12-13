package com.trustdesk.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Dedicated executor for long-running work (evaluation runs). Keeps HTTP worker
 * threads free so unrelated API requests are never blocked by an eval run.
 */
@Configuration
public class AsyncConfig {

    @Bean(name = "evalExecutor")
    public Executor evalExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(10);
        executor.setThreadNamePrefix("eval-");
        executor.initialize();
        return executor;
    }
}

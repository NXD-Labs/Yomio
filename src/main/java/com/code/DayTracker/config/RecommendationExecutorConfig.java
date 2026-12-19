package com.code.DayTracker.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class RecommendationExecutorConfig {
    @Bean(defaultCandidate = false)
    ThreadPoolTaskExecutor recommendationExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("recommendation-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(24);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }
}

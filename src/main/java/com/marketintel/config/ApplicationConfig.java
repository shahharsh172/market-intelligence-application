package com.marketintel.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * Main application configuration class.
 * Configures caching, thread pools, and other application-wide beans.
 */
@Configuration
@ConfigurationProperties(prefix = "market.intelligence")
public class ApplicationConfig {

    private int maxConcurrentScrapers = 5;
    private int cacheSizeLimit = 10000;
    private int cacheExpirationMinutes = 30;

    /**
     * Configures the Caffeine cache manager for high-performance caching.
     * Caches are used to store results of expensive operations like text processing.
     *
     * @return A configured CacheManager instance.
     */
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(cacheSizeLimit)
                .expireAfterWrite(cacheExpirationMinutes, TimeUnit.MINUTES)
                .recordStats());
        return cacheManager;
    }

    /**
     * Configures the thread pool for asynchronous data processing tasks.
     * This pool is used for NLP, signal generation, and data aggregation.
     *
     * @return A configured Executor for data processing.
     */
    @Bean(name = "dataProcessingExecutor")
    public Executor dataProcessingExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(maxConcurrentScrapers * 2);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("DataProcessing-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        return executor;
    }

    /**
     * Configures the thread pool for web scraping tasks.
     * This pool is dedicated to I/O-bound scraping operations to avoid blocking processing threads.
     *
     * @return A configured Executor for web scraping.
     */
    @Bean(name = "webScrapingExecutor")
    public Executor webScrapingExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(maxConcurrentScrapers);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("WebScraping-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(120);
        executor.initialize();
        return executor;
    }

    /**
     * Provides a RestTemplate bean for making HTTP requests.
     * Can be customized with interceptors for logging, auth, etc.
     *
     * @return A RestTemplate instance.
     */
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    // Getters and Setters for configuration properties
    public int getMaxConcurrentScrapers() { return maxConcurrentScrapers; }
    public void setMaxConcurrentScrapers(int maxConcurrentScrapers) { this.maxConcurrentScrapers = maxConcurrentScrapers; }

    public int getCacheSizeLimit() { return cacheSizeLimit; }
    public void setCacheSizeLimit(int cacheSizeLimit) { this.cacheSizeLimit = cacheSizeLimit; }

    public int getCacheExpirationMinutes() { return cacheExpirationMinutes; }
    public void setCacheExpirationMinutes(int cacheExpirationMinutes) { this.cacheExpirationMinutes = cacheExpirationMinutes; }
}
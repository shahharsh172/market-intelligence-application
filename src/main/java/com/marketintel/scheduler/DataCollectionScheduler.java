package com.marketintel.scheduler;

import com.marketintel.repository.TweetDataRepository;
import com.marketintel.service.DataCollectionService;
import com.marketintel.service.SignalGenerationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Scheduler for automated data collection, processing, and cleanup tasks.
 */
@Component
public class DataCollectionScheduler {

    private static final Logger logger = LoggerFactory.getLogger(DataCollectionScheduler.class);

    @Autowired
    private DataCollectionService dataCollectionService;

    @Autowired
    private SignalGenerationService signalGenerationService;
    
    @Autowired
    private TweetDataRepository tweetDataRepository;

    /**
     * Collects market data every 15 minutes.
     */
    @Scheduled(fixedRate = 900000) // 15 minutes in milliseconds
    public void scheduledDataCollection() {
        logger.info("Scheduled data collection task started.");
        try {
            dataCollectionService.collectMarketTweets();
            logger.info("Scheduled data collection task completed.");
        } catch (Exception e) {
            logger.error("Error during scheduled data collection", e);
        }
    }

    /**
     * Processes unprocessed tweets every 30 minutes.
     */
    @Scheduled(fixedRate = 1800000, initialDelay = 60000) // 30 minutes, with 1 min initial delay
    public void scheduledTweetProcessing() {
        logger.info("Scheduled tweet processing task started.");
        try {
            signalGenerationService.processUnprocessedTweets();
            logger.info("Scheduled tweet processing task completed.");
        } catch (Exception e) {
            logger.error("Error during scheduled tweet processing", e);
        }
    }

    /**
     * Cleans up old data every day at 2 AM to manage storage.
     * Deletes records older than 7 days.
     */
    @Scheduled(cron = "0 0 2 * * ?")
    @Transactional
    public void scheduledDataCleanup() {
        logger.info("Scheduled data cleanup task started.");
        try {
            LocalDateTime cutoffTime = LocalDateTime.now().minusDays(7);
            tweetDataRepository.deleteByTimestampBefore(cutoffTime);
            logger.info("Scheduled data cleanup task completed. Removed data older than {}.", cutoffTime);
        } catch (Exception e) {
            logger.error("Error during scheduled data cleanup", e);
        }
    }
}
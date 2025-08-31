package com.marketintel.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.marketintel.entity.TweetData;
import com.marketintel.repository.TweetDataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Service for exporting data in various formats (JSON, CSV).
 * Implements memory-efficient streaming for handling large datasets.
 */
@Service
public class DataExportService {

    private static final Logger logger = LoggerFactory.getLogger(DataExportService.class);
    private static final DateTimeFormatter FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    @Autowired
    private TweetDataRepository tweetDataRepository;

    private final ObjectMapper objectMapper;

    public DataExportService() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    /**
     * Exports tweets to a JSON file using streaming to conserve memory.
     * @param startTime The start of the time range.
     * @param endTime The end of the time range.
     * @param outputDir The directory to save the file.
     * @return A CompletableFuture with the absolute path of the created file.
     */
    public CompletableFuture<String> exportToJson(LocalDateTime startTime, LocalDateTime endTime, String outputDir) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path outputPath = Paths.get(outputDir);
                Files.createDirectories(outputPath);
                String fileName = String.format("tweets_%s.json", LocalDateTime.now().format(FILE_DATE_FORMAT));
                File outputFile = outputPath.resolve(fileName).toFile();

                try (BufferedWriter writer = new BufferedWriter(new FileWriter(outputFile))) {
                    writer.write("[\n");
                    Page<TweetData> page;
                    int pageNumber = 0;
                    boolean firstRecord = true;
                    do {
                        page = tweetDataRepository.findByTimestampBetween(startTime, endTime, PageRequest.of(pageNumber++, 1000));
                        for (TweetData tweet : page.getContent()) {
                            if (!firstRecord) writer.write(",\n");
                            writer.write(objectMapper.writeValueAsString(tweet));
                            firstRecord = false;
                        }
                    } while (page.hasNext());
                    writer.write("\n]");
                }
                logger.info("Exported tweets to JSON: {}", outputFile.getAbsolutePath());
                return outputFile.getAbsolutePath();
            } catch (Exception e) {
                logger.error("Error exporting data to JSON", e);
                throw new RuntimeException("JSON export failed", e);
            }
        });
    }
    
    /**
     * Exports tweets to a CSV file using streaming.
     * @param startTime The start of the time range.
     * @param endTime The end of the time range.
     * @param outputDir The directory to save the file.
     * @return A CompletableFuture with the absolute path of the created file.
     */
    public CompletableFuture<String> exportToCsv(LocalDateTime startTime, LocalDateTime endTime, String outputDir) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path outputPath = Paths.get(outputDir);
                Files.createDirectories(outputPath);
                String fileName = String.format("tweets_%s.csv", LocalDateTime.now().format(FILE_DATE_FORMAT));
                File outputFile = outputPath.resolve(fileName).toFile();

                try (BufferedWriter writer = new BufferedWriter(new FileWriter(outputFile))) {
                    writer.write("tweet_id,username,timestamp,content,sentiment_score,signal_strength,market_relevance_score,hashtags\n");
                    Page<TweetData> page;
                    int pageNumber = 0;
                    do {
                        page = tweetDataRepository.findByTimestampBetween(startTime, endTime, PageRequest.of(pageNumber++, 1000));
                        for (TweetData tweet : page.getContent()) {
                            writer.write(formatTweetAsCsv(tweet));
                            writer.newLine();
                        }
                    } while (page.hasNext());
                }
                logger.info("Exported tweets to CSV: {}", outputFile.getAbsolutePath());
                return outputFile.getAbsolutePath();
            } catch (Exception e) {
                logger.error("Error exporting data to CSV", e);
                throw new RuntimeException("CSV export failed", e);
            }
        });
    }

    private String formatTweetAsCsv(TweetData tweet) {
        return String.join(",",
                escapeCsv(tweet.getTweetId()),
                escapeCsv(tweet.getUsername()),
                escapeCsv(tweet.getTimestamp().toString()),
                escapeCsv(tweet.getContent()),
                escapeCsv(String.valueOf(tweet.getSentimentScore())),
                escapeCsv(String.valueOf(tweet.getSignalStrength())),
                escapeCsv(String.valueOf(tweet.getMarketRelevanceScore())),
                escapeCsv(String.join(";", tweet.getHashtags() != null ? tweet.getHashtags() : List.of()))
        );
    }

    private String escapeCsv(String value) {
        if (value == null) return "\"\"";
        String escaped = value.replace("\"", "\"\"");
        if (escaped.contains(",")) {
            escaped = "\"" + escaped + "\"";
        }
        return escaped.replace("\n", " ").replace("\r", " ");
    }
    
    /**
     * Generates a summary analytics report for a given time period.
     * @param since The start time for the report.
     * @return A map containing analytics data.
     */
    public Map<String, Object> generateAnalyticsReport(LocalDateTime since) {
        Map<String, Object> report = new HashMap<>();
        try {
            report.put("time_range_start", since.toString());
            report.put("total_tweets", tweetDataRepository.findTweetsByTimeRange(since, LocalDateTime.now()).size());
            
            List<Object[]> sentimentDist = tweetDataRepository.getSentimentDistribution(since);
            if (!sentimentDist.isEmpty() && sentimentDist.get(0) != null) {
                Object[] dist = sentimentDist.get(0);
                report.put("positive_tweets", dist[0]);
                report.put("neutral_tweets", dist[1]);
                report.put("negative_tweets", dist[2]);
            }

            List<Object[]> topHashtags = tweetDataRepository.getTopHashtags(since, PageRequest.of(0, 10));
            report.put("top_hashtags", topHashtags);
            
            report.put("hourly_tweet_distribution", tweetDataRepository.getTweetCountByHour(since));

            logger.info("Successfully generated analytics report.");
        } catch (Exception e) {
            logger.error("Error generating analytics report", e);
            report.put("error", "Could not generate report: " + e.getMessage());
        }
        return report;
    }
}

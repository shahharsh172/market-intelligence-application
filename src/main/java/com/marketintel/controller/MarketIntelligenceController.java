package com.marketintel.controller;

import com.marketintel.entity.TweetData;
import com.marketintel.service.DataCollectionService;
import com.marketintel.service.DataExportService;
import com.marketintel.service.SignalGenerationService;
import com.marketintel.service.SignalGenerationService.MarketSignal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * REST Controller for the Market Intelligence System.
 * Provides API endpoints for data collection, signal generation, analytics, and data export.
 */
@RestController
@RequestMapping("/api/v1/market-intelligence")
@CrossOrigin(origins = "*") // Allow cross-origin requests
public class MarketIntelligenceController {

    private static final Logger logger = LoggerFactory.getLogger(MarketIntelligenceController.class);

    @Autowired
    private DataCollectionService dataCollectionService;

    @Autowired
    private SignalGenerationService signalGenerationService;

    @Autowired
    private DataExportService dataExportService;

    /**
     * Triggers the data collection process manually.
     * @return A response entity with the status of the collection task.
     */
    @PostMapping("/collect")
    public ResponseEntity<Map<String, Object>> collectData() {
        logger.info("Manual data collection triggered via API");
        try {
            CompletableFuture<List<TweetData>> future = dataCollectionService.collectMarketTweets();
            List<TweetData> collectedTweets = future.get(); // Blocks until completion

            Map<String, Object> response = new HashMap<>();
            response.put("status", "success");
            response.put("collected_tweets", collectedTweets.size());
            response.put("timestamp", LocalDateTime.now());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error during manual data collection", e);
            return createErrorResponse("Data collection failed: " + e.getMessage());
        }
    }

    /**
     * Generates and retrieves aggregated market signals.
     * @param lookbackHours The number of hours to look back for data.
     * @return A response entity containing the list of generated market signals.
     */
    @GetMapping("/signals")
    public ResponseEntity<Map<String, Object>> getMarketSignals(
            @RequestParam(defaultValue = "24") int lookbackHours) {
        logger.info("API request to generate market signals for last {} hours", lookbackHours);
        try {
            CompletableFuture<List<MarketSignal>> future = signalGenerationService.generateMarketSignals(lookbackHours);
            List<MarketSignal> signals = future.get();

            Map<String, Object> response = new HashMap<>();
            response.put("status", "success");
            response.put("signals", signals);
            response.put("signal_count", signals.size());
            response.put("lookback_hours", lookbackHours);
            response.put("timestamp", LocalDateTime.now());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error generating market signals", e);
            return createErrorResponse("Signal generation failed: " + e.getMessage());
        }
    }

    /**
     * Retrieves statistics about the data collection process.
     * @return A response entity with collection stats.
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getStats() {
        try {
            Map<String, Object> stats = dataCollectionService.getCollectionStats();
            stats.put("timestamp", LocalDateTime.now());
            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            logger.error("Error retrieving collection stats", e);
            return createErrorResponse("Failed to get stats: " + e.getMessage());
        }
    }

    /**
     * Exports collected data to a specified format (JSON or CSV).
     * @param format The desired output format ("json" or "csv").
     * @param startTime The start of the time range for data export.
     * @param endTime The end of the time range for data export.
     * @param outputDir The directory to save the exported file.
     * @return A response entity with the path to the exported file.
     */
    @PostMapping("/export")
    public ResponseEntity<Map<String, Object>> exportData(
            @RequestParam String format,
            @RequestParam(required = false) String startTime,
            @RequestParam(required = false) String endTime,
            @RequestParam(defaultValue = "./data/exports") String outputDir) {

        try {
            LocalDateTime start = (startTime != null) ? LocalDateTime.parse(startTime) : LocalDateTime.now().minusDays(1);
            LocalDateTime end = (endTime != null) ? LocalDateTime.parse(endTime) : LocalDateTime.now();

            CompletableFuture<String> exportFuture;
            if ("json".equalsIgnoreCase(format)) {
                exportFuture = dataExportService.exportToJson(start, end, outputDir);
            } else if ("csv".equalsIgnoreCase(format)) {
                exportFuture = dataExportService.exportToCsv(start, end, outputDir);
            } else {
                throw new IllegalArgumentException("Unsupported format: " + format + ". Use 'json' or 'csv'.");
            }

            String filePath = exportFuture.get();
            Map<String, Object> response = new HashMap<>();
            response.put("status", "success");
            response.put("file_path", filePath);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error exporting data", e);
            return createErrorResponse("Data export failed: " + e.getMessage());
        }
    }

    /**
     * Generates and retrieves an analytics report.
     * @param lookbackHours The number of hours to look back for the report.
     * @return A response entity containing the analytics report.
     */
    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> getAnalytics(
            @RequestParam(defaultValue = "24") int lookbackHours) {
        try {
            LocalDateTime since = LocalDateTime.now().minusHours(lookbackHours);
            Map<String, Object> report = dataExportService.generateAnalyticsReport(since);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            logger.error("Error generating analytics report", e);
            return createErrorResponse("Analytics generation failed: " + e.getMessage());
        }
    }

    /**
     * Manually triggers the processing of unprocessed tweets.
     * @return A response entity indicating the process has started.
     */
    @PostMapping("/process")
    public ResponseEntity<Map<String, String>> processUnprocessedTweets() {
        try {
            signalGenerationService.processUnprocessedTweets();
            Map<String, String> response = new HashMap<>();
            response.put("status", "processing_started");
            response.put("message", "Asynchronous processing of unprocessed tweets has been initiated.");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error initiating tweet processing", e);
            Map<String, String> errorResponse = new HashMap<>();
            errorResponse.put("status", "error");
            errorResponse.put("message", e.getMessage());
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }

    /**
     * Provides a simple health check endpoint.
     * @return A response entity indicating the service is healthy.
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "healthy");
        health.put("timestamp", LocalDateTime.now());
        health.put("version", "1.0.0");
        return ResponseEntity.ok(health);
    }

    private ResponseEntity<Map<String, Object>> createErrorResponse(String message) {
        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("status", "error");
        errorResponse.put("message", message);
        errorResponse.put("timestamp", LocalDateTime.now());
        return ResponseEntity.internalServerError().body(errorResponse);
    }
}
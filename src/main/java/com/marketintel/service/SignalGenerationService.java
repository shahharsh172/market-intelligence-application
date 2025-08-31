package com.marketintel.service;

import com.marketintel.entity.TweetData;
import com.marketintel.repository.TweetDataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * Service for converting processed text data into quantitative trading signals.
 * Implements signal aggregation, confidence scoring, and composite signal generation.
 */
@Service
public class SignalGenerationService {

    private static final Logger logger = LoggerFactory.getLogger(SignalGenerationService.class);

    @Autowired
    private TweetDataRepository tweetDataRepository;

    @Autowired
    private TextProcessingService textProcessingService;

    /**
     * Data class representing an aggregated market signal for a symbol.
     */
    public static class MarketSignal {
        private String symbol;
        private double signalStrength;
        private double confidence;
        private double avgSentiment;
        private int sampleSize;
        
        // Getters and Setters
        public String getSymbol() { return symbol; }
        public void setSymbol(String s) { this.symbol = s; }
        public double getSignalStrength() { return signalStrength; }
        public void setSignalStrength(double ss) { this.signalStrength = ss; }
        public double getConfidence() { return confidence; }
        public void setConfidence(double c) { this.confidence = c; }
        public double getAvgSentiment() { return avgSentiment; }
        public void setAvgSentiment(double as) { this.avgSentiment = as; }
        public int getSampleSize() { return sampleSize; }
        public void setSampleSize(int ss) { this.sampleSize = ss; }
    }

    /**
     * Generates aggregated market signals from recent tweet data.
     * @param lookbackHours The number of hours to look back for data.
     * @return A CompletableFuture with a list of generated MarketSignal objects.
     */
    @Async("dataProcessingExecutor")
    public CompletableFuture<List<MarketSignal>> generateMarketSignals(int lookbackHours) {
        logger.info("Generating market signals for the last {} hours.", lookbackHours);
        try {
            LocalDateTime since = LocalDateTime.now().minusHours(lookbackHours);
            List<TweetData> recentTweets = tweetDataRepository.findSignalTweets(0.4, 5, since);
            
            Map<String, List<TweetData>> tweetsBySymbol = groupTweetsBySymbol(recentTweets);
            
            List<MarketSignal> signals = tweetsBySymbol.entrySet().stream()
                .map(entry -> aggregateSignalForSymbol(entry.getKey(), entry.getValue()))
                .filter(Optional::isPresent)
                .map(Optional::get)
                .filter(signal -> signal.getSampleSize() >= 3) // Min sample size for a reliable signal
                .sorted(Comparator.comparingDouble(s -> -s.getSignalStrength() * s.getConfidence()))
                .collect(Collectors.toList());

            logger.info("Generated {} market signals.", signals.size());
            return CompletableFuture.completedFuture(signals);
        } catch (Exception e) {
            logger.error("Error during market signal generation", e);
            return CompletableFuture.completedFuture(Collections.emptyList());
        }
    }
    
    private Map<String, List<TweetData>> groupTweetsBySymbol(List<TweetData> tweets) {
        Map<String, List<TweetData>> groupedTweets = new HashMap<>();
        for (TweetData tweet : tweets) {
            Set<String> entities = textProcessingService.extractMarketEntities(tweet.getCleanedContent());
            if (entities.isEmpty()) {
                entities.add("MARKET_OVERALL");
            }
            for (String entity : entities) {
                groupedTweets.computeIfAbsent(entity, k -> new ArrayList<>()).add(tweet);
            }
        }
        return groupedTweets;
    }

    private Optional<MarketSignal> aggregateSignalForSymbol(String symbol, List<TweetData> tweets) {
        if (tweets.isEmpty()) return Optional.empty();

        double totalWeightedSentiment = 0.0;
        double totalWeight = 0.0;
        List<Double> sentiments = new ArrayList<>();

        for (TweetData tweet : tweets) {
            if (tweet.getSentimentScore() == null) continue;
            double weight = calculateTweetWeight(tweet);
            totalWeightedSentiment += tweet.getSentimentScore() * weight;
            totalWeight += weight;
            sentiments.add(tweet.getSentimentScore());
        }

        if (totalWeight == 0) return Optional.empty();

        double avgSentiment = totalWeightedSentiment / totalWeight;

        MarketSignal signal = new MarketSignal();
        signal.setSymbol(symbol);
        signal.setSampleSize(tweets.size());
        signal.setAvgSentiment(avgSentiment);
        signal.setSignalStrength(calculateSignalStrength(tweets, avgSentiment));
        signal.setConfidence(calculateConfidence(sentiments));
        return Optional.of(signal);
    }
    
    private double calculateTweetWeight(TweetData tweet) {
        double engagementWeight = Math.log1p(tweet.getEngagementScore());
        long hoursAgo = java.time.Duration.between(tweet.getTimestamp(), LocalDateTime.now()).toHours();
        double recencyWeight = Math.exp(-hoursAgo / 24.0); // Exponential decay
        return engagementWeight * recencyWeight;
    }

    private double calculateSignalStrength(List<TweetData> tweets, double avgSentiment) {
        double sentimentMagnitude = Math.abs(avgSentiment);
        double volumeFactor = Math.log1p(tweets.size()) / Math.log1p(100); // Normalize against 100 tweets
        double avgEngagement = tweets.stream().mapToDouble(TweetData::getEngagementScore).average().orElse(0.0);
        double engagementFactor = Math.log1p(avgEngagement) / Math.log1p(1000); // Normalize against 1000 score
        return Math.min(1.0, sentimentMagnitude * volumeFactor * engagementFactor);
    }
    
    private double calculateConfidence(List<Double> sentiments) {
        if (sentiments.size() < 2) return 0.1;
        double mean = sentiments.stream().mapToDouble(d -> d).average().orElse(0.0);
        double stdDev = Math.sqrt(sentiments.stream().mapToDouble(d -> Math.pow(d - mean, 2)).average().orElse(0.0));
        
        // Confidence is higher for lower variance and larger sample size
        double varianceComponent = Math.exp(-stdDev);
        double sampleSizeComponent = 1 - Math.exp(-sentiments.size() / 10.0); // Reaches ~95% confidence at 30 samples
        return varianceComponent * sampleSizeComponent;
    }
    
    /**
     * Processes a batch of unprocessed tweets to calculate their individual signal metrics.
     * @return A CompletableFuture that completes when the batch is processed.
     */
    @Async("dataProcessingExecutor")
    public CompletableFuture<Void> processUnprocessedTweets() {
        logger.info("Starting batch processing of unprocessed tweets.");
        try {
            List<TweetData> unprocessed = tweetDataRepository.findByIsProcessedFalseOrderByCreatedAtAsc(PageRequest.of(0, 500));
            for (TweetData tweet : unprocessed) {
                processSingleTweet(tweet);
            }
            tweetDataRepository.saveAll(unprocessed);
            logger.info("Batch processed {} tweets.", unprocessed.size());
        } catch (Exception e) {
            logger.error("Error during batch processing of tweets", e);
        }
        return CompletableFuture.completedFuture(null);
    }

    private void processSingleTweet(TweetData tweet) {
        if(tweet.getCleanedContent() == null) tweet.setCleanedContent(textProcessingService.cleanText(tweet.getContent()));

        tweet.setSentimentScore(textProcessingService.calculateSentimentScore(tweet.getCleanedContent()));
        tweet.setMarketRelevanceScore(textProcessingService.calculateMarketRelevanceScore(tweet.getCleanedContent(), tweet.getHashtags()));
        tweet.setSignalStrength(calculateIndividualSignalStrength(tweet));
        tweet.setIsProcessed(true);
    }

    private double calculateIndividualSignalStrength(TweetData tweet) {
        double sentiment = tweet.getSentimentScore() != null ? Math.abs(tweet.getSentimentScore()) : 0.0;
        double relevance = tweet.getMarketRelevanceScore() != null ? tweet.getMarketRelevanceScore() : 0.0;
        double engagement = Math.log1p(tweet.getEngagementScore()) / Math.log1p(1000); // Normalize
        return (sentiment * 0.5) + (relevance * 0.3) + (engagement * 0.2);
    }
}
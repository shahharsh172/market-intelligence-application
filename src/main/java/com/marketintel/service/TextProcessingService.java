package com.marketintel.service;

import org.apache.commons.text.StringEscapeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service for text processing, cleaning, and feature extraction.
 * Handles Unicode normalization, market-specific sentiment analysis, and entity extraction.
 */
@Service
public class TextProcessingService {

    private static final Logger logger = LoggerFactory.getLogger(TextProcessingService.class);

    // Regex patterns for efficient text cleaning
    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+|www\\.\\S+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-zA-Z0-9#@\\s]");
    private static final Pattern MULTIPLE_SPACES = Pattern.compile("\\s+");

    // Context-specific stop words to be removed during tokenization
    private static final Set<String> STOP_WORDS = Set.of(
        "a", "an", "and", "are", "as", "at", "be", "by", "for", "from", "has", "he", "in", "is", "it", "its",
        "of", "on", "that", "the", "to", "was", "were", "will", "with", "the", "this", "but", "they", "have",
        "had", "what", "said", "each", "which", "she", "do", "how", "their", "if", "up", "out", "many", "then", "market"
    );
    
    // Curated lists of positive and negative words for financial sentiment analysis
    private static final Set<String> POSITIVE_WORDS = Set.of(
        "bullish", "up", "rise", "gain", "profit", "buy", "good", "strong", "positive", "growth", "increase",
        "boom", "rally", "surge", "jump", "soar", "climb", "advance", "outperform", "beat", "exceed", "breakout", "long", "hold"
    );
    
    private static final Set<String> NEGATIVE_WORDS = Set.of(
        "bearish", "down", "fall", "loss", "sell", "bad", "weak", "negative", "decline", "decrease",
        "crash", "plunge", "drop", "slide", "tumble", "slump", "retreat", "underperform", "miss", "below", "correction", "short", "exit"
    );

    /**
     * Cleans and normalizes raw text content. This operation is cached for performance.
     * It removes URLs, decodes HTML, normalizes Unicode, removes special characters, and converts to lowercase.
     * @param text The raw text to clean.
     * @return The cleaned and normalized text.
     */
    @Cacheable("cleanedText")
    public String cleanText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        try {
            String cleaned = URL_PATTERN.matcher(text).replaceAll(" ");
            cleaned = StringEscapeUtils.unescapeHtml4(cleaned);
            cleaned = Normalizer.normalize(cleaned, Normalizer.Form.NFC);
            cleaned = NON_ALPHANUMERIC.matcher(cleaned).replaceAll(" ");
            cleaned = MULTIPLE_SPACES.matcher(cleaned).replaceAll(" ");
            return cleaned.trim().toLowerCase();
        } catch (Exception e) {
            logger.error("Error cleaning text: '{}'", text, e);
            return text.trim().toLowerCase(); // Return best effort on error
        }
    }

    /**
     * Tokenizes cleaned text into a list of meaningful words, removing stop words and numbers.
     * @param text The text to tokenize.
     * @return A list of tokens.
     */
    public List<String> tokenize(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(text.split("\\s+"))
                .filter(token -> token.length() > 2 && !STOP_WORDS.contains(token) && !token.matches("\\d+"))
                .collect(Collectors.toList());
    }

    /**
     * Calculates a sentiment score tailored for the financial market context.
     * This operation is cached to avoid re-computation.
     * @param text The cleaned text to analyze.
     * @return A sentiment score between -1 (very negative) and 1 (very positive).
     */
    @Cacheable("sentimentScore")
    public double calculateSentimentScore(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0.0;
        }
        List<String> tokens = tokenize(text);
        if (tokens.isEmpty()) {
            return 0.0;
        }
        
        long positiveCount = tokens.stream().filter(POSITIVE_WORDS::contains).count();
        long negativeCount = tokens.stream().filter(NEGATIVE_WORDS::contains).count();

        long totalSentimentWords = positiveCount + negativeCount;
        if (totalSentimentWords == 0) {
            return 0.0;
        }

        return (double) (positiveCount - negativeCount) / totalSentimentWords;
    }

    /**
     * Calculates a score indicating the text's relevance to the Indian stock market.
     * @param text The cleaned text.
     * @param hashtags The list of hashtags from the original text.
     * @return A relevance score between 0 (not relevant) and 1 (highly relevant).
     */
    public double calculateMarketRelevanceScore(String text, List<String> hashtags) {
        if (text == null || text.trim().isEmpty()) {
            return 0.0;
        }
        double score = 0.0;
        String lowerText = text.toLowerCase();

        // Check for core market terms
        List<String> coreTerms = Arrays.asList("nifty", "sensex", "nse", "bse", "stock", "equity", "trading", "investment", "banknifty", "intraday");
        for (String term : coreTerms) {
            if (lowerText.contains(term)) {
                score += 0.4;
            }
        }

        // Check for relevant hashtags
        if (hashtags != null) {
            List<String> targetHashtags = Arrays.asList("#nifty50", "#sensex", "#banknifty", "#intraday", "#stockmarket");
            for (String hashtag : hashtags) {
                if (targetHashtags.contains(hashtag.toLowerCase())) {
                    score += 0.5;
                }
            }
        }
        return Math.min(1.0, score);
    }

    /**
     * Extracts key market entities like company names and indices from text.
     * @param text The cleaned text.
     * @return A set of identified entities found in the text.
     */
    public Set<String> extractMarketEntities(String text) {
        Set<String> entities = new HashSet<>();
        if (text == null || text.trim().isEmpty()) {
            return entities;
        }
        String upperText = text.toUpperCase();

        // Major Indian stock indices
        List<String> indices = Arrays.asList("NIFTY", "SENSEX", "BANKNIFTY", "NIFTY50", "MIDCAP", "SMALLCAP");
        indices.forEach(index -> {
            if (upperText.contains(index)) entities.add(index);
        });

        // A sample list of major Indian companies (NIFTY 50 components)
        List<String> companies = Arrays.asList(
            "RELIANCE", "TCS", "INFY", "HDFCBANK", "ICICIBANK", "ITC", "HINDUNILVR", "SBIN", "BHARTIARTL",
            "ASIANPAINT", "MARUTI", "KOTAKBANK", "LT", "TITAN", "NESTLEIND", "ULTRACEMCO"
        );
        companies.forEach(company -> {
            if (upperText.contains(company)) entities.add(company);
        });
        
        return entities;
    }
}
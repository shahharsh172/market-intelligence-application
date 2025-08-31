package com.marketintel.service;

import com.marketintel.entity.TweetData;
import com.marketintel.repository.TweetDataRepository;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service responsible for collecting market intelligence data from various web sources.
 * Implements rate limiting, deduplication, and efficient data extraction logic.
 */
@Service
public class DataCollectionService {

    private static final Logger logger = LoggerFactory.getLogger(DataCollectionService.class);

    private static final List<String> TARGET_HASHTAGS = Arrays.asList(
            "#nifty50", "#sensex", "#intraday", "#banknifty", "#stockmarket", "#trading", "#nse", "#bse");

    private static final Pattern HASHTAG_PATTERN = Pattern.compile("#\\w{2,}");
    private static final Pattern MENTION_PATTERN = Pattern.compile("@\\w+");

    @Autowired
    private TweetDataRepository tweetDataRepository;

    @Autowired
    private TextProcessingService textProcessingService;

    private final Bucket rateLimiter = Bucket.builder()
            .addLimit(Bandwidth.classic(60, Refill.intervally(60, Duration.ofMinutes(1))))
            .build();

    private final Set<String> processedTweetIds = Collections.newSetFromMap(new ConcurrentHashMap<>());

    /**
     * Asynchronously collects market-related tweets from multiple sources.
     * @return A CompletableFuture containing a list of newly saved TweetData.
     */
    @Async("webScrapingExecutor")
    public CompletableFuture<List<TweetData>> collectMarketTweets() {
        logger.info("Starting market intelligence data collection cycle.");
        try {
            List<TweetData> allCollectedTweets = new ArrayList<>();
            allCollectedTweets.addAll(scrapeFinancialNews());
            allCollectedTweets.addAll(scrapeRedditFinance());

            List<TweetData> uniqueTweets = deduplicateTweets(allCollectedTweets);
            List<TweetData> savedTweets = saveTweets(uniqueTweets);

            logger.info("Successfully collected and saved {} new unique tweets.", savedTweets.size());
            return CompletableFuture.completedFuture(savedTweets);
        } catch (Exception e) {
            logger.error("An unexpected error occurred during the data collection cycle", e);
            return CompletableFuture.completedFuture(Collections.emptyList());
        }
    }

    private List<TweetData> scrapeFinancialNews() {
        List<String> newsUrls = Arrays.asList(
            "https://www.moneycontrol.com/news/business/markets/",
            "https://economictimes.indiatimes.com/markets");
        
        List<TweetData> tweets = new ArrayList<>();
        for (String url : newsUrls) {
            try {
                if (!rateLimiter.tryConsume(1)) {
                    logger.warn("Rate limit reached for {}, skipping.", url);
                    continue;
                }
                Document doc = Jsoup.connect(url).userAgent("Mozilla/5.0").timeout(15000).get();
                Elements articles = doc.select("article, .news-item, .eachStory");
                for (Element article : articles) {
                    TweetData tweet = extractNewsAsTweet(article, url);
                    if (tweet != null && isMarketRelevant(tweet.getContent())) {
                        tweets.add(tweet);
                    }
                }
            } catch (Exception e) {
                logger.error("Error scraping news from {}: {}", url, e.getMessage());
            }
        }
        return tweets;
    }
    
    private TweetData extractNewsAsTweet(Element article, String source) {
        try {
            String headline = Optional.ofNullable(article.select("h1, h2, h3, .title, .g_evt").first()).map(Element::text).orElse(null);
            if (headline == null || headline.trim().isEmpty()) return null;
            
            String tweetId = "news_" + source.hashCode() + "_" + headline.hashCode();
            LocalDateTime timestamp = LocalDateTime.now(); // News sites often lack precise times
            
            return new TweetData(tweetId, "news_source", timestamp, headline, extractMentions(headline), extractHashtags(headline));
        } catch (Exception e) {
            logger.debug("Could not extract news article as tweet: {}", e.getMessage());
            return null;
        }
    }
    
    private List<TweetData> scrapeRedditFinance() {
        List<String> redditUrls = Arrays.asList(
            "https://old.reddit.com/r/IndiaInvestments/new/",
            "https://old.reddit.com/r/IndianStockMarket/new/");

        List<TweetData> tweets = new ArrayList<>();
        for (String url : redditUrls) {
             try {
                if (!rateLimiter.tryConsume(1)) {
                    logger.warn("Rate limit reached for {}, skipping.", url);
                    continue;
                }
                Document doc = Jsoup.connect(url).userAgent("Mozilla/5.0 (compatible; MarketBot/1.0)").timeout(15000).get();
                Elements posts = doc.select(".thing[data-type='link']");
                for (Element post : posts) {
                    TweetData tweet = extractRedditPost(post);
                    if (tweet != null && isMarketRelevant(tweet.getContent())) {
                        tweets.add(tweet);
                    }
                }
            } catch (Exception e) {
                logger.error("Error scraping Reddit {}: {}", url, e.getMessage());
            }
        }
        return tweets;
    }

    private TweetData extractRedditPost(Element post) {
        try {
            String title = post.select("a.title").first().text();
            String author = post.select(".author").first().text();
            String scoreStr = post.select(".score.unvoted").attr("title");
            String timeStr = post.select("time").first().attr("datetime");

            String tweetId = "reddit_" + post.attr("data-fullname");
            LocalDateTime timestamp = parseTimestamp(timeStr);
            
            TweetData tweet = new TweetData(tweetId, "u/" + author, timestamp, title, extractMentions(title), extractHashtags(title));
            tweet.setLikeCount(Integer.parseInt(scoreStr));
            return tweet;
        } catch (Exception e) {
            logger.debug("Could not extract Reddit post: {}", e.getMessage());
            return null;
        }
    }

    private boolean isMarketRelevant(String content) {
        if (content == null) return false;
        String lowerContent = content.toLowerCase();
        return TARGET_HASHTAGS.stream().anyMatch(h -> lowerContent.contains(h.substring(1))) ||
               Arrays.asList("nifty", "sensex", "stock", "market", "trading", "bse", "nse").stream().anyMatch(lowerContent::contains);
    }
    
    private List<String> extractHashtags(String text) {
        if (text == null) return new ArrayList<>();
        Matcher matcher = HASHTAG_PATTERN.matcher(text);
        List<String> hashtags = new ArrayList<>();
        while (matcher.find()) {
            hashtags.add(matcher.group().toLowerCase());
        }
        return hashtags;
    }
    
    private List<String> extractMentions(String text) {
        if (text == null) return new ArrayList<>();
        Matcher matcher = MENTION_PATTERN.matcher(text);
        List<String> mentions = new ArrayList<>();
        while (matcher.find()) {
            mentions.add(matcher.group().toLowerCase());
        }
        return mentions;
    }
    
    private LocalDateTime parseTimestamp(String timestamp) {
        if (timestamp == null || timestamp.trim().isEmpty()) return LocalDateTime.now();
        try {
            return LocalDateTime.parse(timestamp.replaceAll("Z$", ""));
        } catch (DateTimeParseException e) {
            logger.debug("Could not parse timestamp '{}'", timestamp);
            return LocalDateTime.now();
        }
    }

    private List<TweetData> deduplicateTweets(List<TweetData> tweets) {
        return tweets.stream()
            .filter(t -> !processedTweetIds.contains(t.getTweetId())) // Quick check against in-memory set
            .filter(t -> !tweetDataRepository.existsByTweetId(t.getTweetId())) // DB check
            .collect(Collectors.toList());
    }

    private List<TweetData> saveTweets(List<TweetData> tweets) {
        List<TweetData> savedTweets = new ArrayList<>();
        for (TweetData tweet : tweets) {
            try {
                tweet.setCleanedContent(textProcessingService.cleanText(tweet.getContent()));
                savedTweets.add(tweetDataRepository.save(tweet));
                processedTweetIds.add(tweet.getTweetId());
            } catch (Exception e) {
                logger.error("Error saving tweet {}: {}", tweet.getTweetId(), e.getMessage());
            }
        }
        return savedTweets;
    }
    
    public Map<String, Object> getCollectionStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total_tweets_in_db", tweetDataRepository.count());
        stats.put("tweets_in_last_24h", tweetDataRepository.findTweetsByTimeRange(LocalDateTime.now().minusDays(1), LocalDateTime.now()).size());
        stats.put("rate_limit_tokens_remaining", rateLimiter.getAvailableTokens());
        return stats;
    }
}

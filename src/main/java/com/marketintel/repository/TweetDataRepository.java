package com.marketintel.repository;

import com.marketintel.entity.TweetData;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for TweetData entity operations.
 * Provides efficient data access patterns optimized for market intelligence queries.
 */
@Repository
public interface TweetDataRepository extends JpaRepository<TweetData, Long> {

    Optional<TweetData> findByTweetId(String tweetId);

    boolean existsByTweetId(String tweetId);

    @Query("SELECT t FROM TweetData t WHERE t.timestamp BETWEEN :startTime AND :endTime ORDER BY t.timestamp DESC")
    List<TweetData> findTweetsByTimeRange(@Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime);

    List<TweetData> findByIsProcessedFalseOrderByCreatedAtAsc(Pageable pageable);

    @Query("SELECT AVG(t.marketRelevanceScore), MIN(t.marketRelevanceScore), MAX(t.marketRelevanceScore), COUNT(t) " +
           "FROM TweetData t WHERE t.timestamp >= :since AND t.marketRelevanceScore IS NOT NULL")
    List<Object[]> getMarketRelevanceStats(@Param("since") LocalDateTime since);

    @Query("SELECT " +
           "SUM(CASE WHEN t.sentimentScore > 0.1 THEN 1 ELSE 0 END) as positive, " +
           "SUM(CASE WHEN t.sentimentScore BETWEEN -0.1 AND 0.1 THEN 1 ELSE 0 END) as neutral, " +
           "SUM(CASE WHEN t.sentimentScore < -0.1 THEN 1 ELSE 0 END) as negative " +
           "FROM TweetData t WHERE t.timestamp >= :since AND t.sentimentScore IS NOT NULL")
    List<Object[]> getSentimentDistribution(@Param("since") LocalDateTime since);

    @Query("SELECT h, COUNT(h) as frequency FROM TweetData t JOIN t.hashtags h " +
           "WHERE t.timestamp >= :since GROUP BY h ORDER BY COUNT(h) DESC")
    List<Object[]> getTopHashtags(@Param("since") LocalDateTime since, Pageable pageable);

    @Query("SELECT t FROM TweetData t WHERE t.marketRelevanceScore >= :minRelevance " +
           "AND (t.likeCount + t.retweetCount + t.replyCount + t.quoteCount) >= :minEngagement " +
           "AND t.timestamp >= :since ORDER BY t.signalStrength DESC, t.timestamp DESC")
    List<TweetData> findSignalTweets(@Param("minRelevance") Double minRelevance,
                                   @Param("minEngagement") Integer minEngagement,
                                   @Param("since") LocalDateTime since);

    void deleteByTimestampBefore(LocalDateTime cutoffTime);

    @Query("SELECT FUNCTION('DATE_TRUNC', 'hour', t.timestamp) as hourBucket, COUNT(t) " +
           "FROM TweetData t WHERE t.timestamp >= :since GROUP BY hourBucket ORDER BY hourBucket")
    List<Object[]> getTweetCountByHour(@Param("since") LocalDateTime since);
    
    Page<TweetData> findByTimestampBetween(LocalDateTime startTime, LocalDateTime endTime, Pageable pageable);
}
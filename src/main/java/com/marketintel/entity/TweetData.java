package com.marketintel.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Entity representing scraped tweet data relevant to market intelligence.
 * This class is mapped to the 'tweet_data' table in the database.
 */
@Entity
@Table(name = "tweet_data", indexes = {
    @Index(name = "idx_tweet_timestamp", columnList = "timestamp"),
    @Index(name = "idx_tweet_username", columnList = "username"),
    @Index(name = "idx_tweet_sentiment_score", columnList = "sentimentScore"),
    @Index(name = "idx_tweet_created_at", columnList = "createdAt")
})
public class TweetData {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    @NotBlank(message = "Tweet ID cannot be blank")
    private String tweetId;

    @Column(nullable = false)
    @NotBlank(message = "Username cannot be blank")
    private String username;

    @Column(nullable = false)
    @NotNull(message = "Timestamp cannot be null")
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime timestamp;

    @Lob
    @Column(columnDefinition = "TEXT", nullable = false)
    @NotBlank(message = "Content cannot be blank")
    @Size(max = 4000, message = "Content length cannot exceed 4000 characters")
    private String content;
    
    @Lob
    @Column(name = "cleaned_content", columnDefinition = "TEXT")
    private String cleanedContent;

    private Integer likeCount = 0;
    private Integer retweetCount = 0;
    private Integer replyCount = 0;
    private Integer quoteCount = 0;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "tweet_mentions", joinColumns = @JoinColumn(name = "tweet_data_id"))
    @Column(name = "mention")
    private List<String> mentions;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "tweet_hashtags", joinColumns = @JoinColumn(name = "tweet_data_id"))
    @Column(name = "hashtag")
    private List<String> hashtags;

    private Double sentimentScore;
    private Double signalStrength;
    private Double marketRelevanceScore;
    private String languageCode = "en";
    private Boolean isProcessed = false;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    // Constructors
    public TweetData() {}

    public TweetData(String tweetId, String username, LocalDateTime timestamp, String content, List<String> mentions, List<String> hashtags) {
        this.tweetId = tweetId;
        this.username = username;
        this.timestamp = timestamp;
        this.content = content;
        this.mentions = mentions;
        this.hashtags = hashtags;
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTweetId() { return tweetId; }
    public void setTweetId(String tweetId) { this.tweetId = tweetId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getCleanedContent() { return cleanedContent; }
    public void setCleanedContent(String cleanedContent) { this.cleanedContent = cleanedContent; }
    public Integer getLikeCount() { return likeCount; }
    public void setLikeCount(Integer likeCount) { this.likeCount = likeCount; }
    public Integer getRetweetCount() { return retweetCount; }
    public void setRetweetCount(Integer retweetCount) { this.retweetCount = retweetCount; }
    public Integer getReplyCount() { return replyCount; }
    public void setReplyCount(Integer replyCount) { this.replyCount = replyCount; }
    public Integer getQuoteCount() { return quoteCount; }
    public void setQuoteCount(Integer quoteCount) { this.quoteCount = quoteCount; }
    public List<String> getMentions() { return mentions; }
    public void setMentions(List<String> mentions) { this.mentions = mentions; }
    public List<String> getHashtags() { return hashtags; }
    public void setHashtags(List<String> hashtags) { this.hashtags = hashtags; }
    public Double getSentimentScore() { return sentimentScore; }
    public void setSentimentScore(Double sentimentScore) { this.sentimentScore = sentimentScore; }
    public Double getSignalStrength() { return signalStrength; }
    public void setSignalStrength(Double signalStrength) { this.signalStrength = signalStrength; }
    public Double getMarketRelevanceScore() { return marketRelevanceScore; }
    public void setMarketRelevanceScore(Double marketRelevanceScore) { this.marketRelevanceScore = marketRelevanceScore; }
    public String getLanguageCode() { return languageCode; }
    public void setLanguageCode(String languageCode) { this.languageCode = languageCode; }
    public Boolean getIsProcessed() { return isProcessed; }
    public void setIsProcessed(Boolean isProcessed) { this.isProcessed = isProcessed; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    /**
     * Calculates a weighted engagement score based on interaction metrics.
     * Retweets and quotes are given higher weights as they indicate stronger engagement.
     * @return The calculated engagement score.
     */
    public Double getEngagementScore() {
        int likes = (likeCount != null) ? likeCount : 0;
        int retweets = (retweetCount != null) ? retweetCount : 0;
        int replies = (replyCount != null) ? replyCount : 0;
        int quotes = (quoteCount != null) ? quoteCount : 0;
        return (likes * 1.0) + (retweets * 3.0) + (replies * 2.0) + (quotes * 2.5);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TweetData tweetData = (TweetData) o;
        return Objects.equals(tweetId, tweetData.tweetId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tweetId);
    }

    @Override
    public String toString() {
        return "TweetData{" +
                "id=" + id +
                ", tweetId='" + tweetId + '\'' +
                ", username='" + username + '\'' +
                ", timestamp=" + timestamp +
                ", content='" + (content != null ? content.substring(0, Math.min(50, content.length())) + "..." : "") + '\'' +
                ", engagementScore=" + getEngagementScore() +
                ", sentimentScore=" + sentimentScore +
                '}';
    }
}
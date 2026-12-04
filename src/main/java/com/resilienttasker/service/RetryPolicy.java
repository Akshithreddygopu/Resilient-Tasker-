package com.resilienttasker.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Calculates exponential backoff retry schedules and determines retry eligibility.
 * Ensures tasks never block worker threads while waiting for a retry.
 */
@Component
public class RetryPolicy {

    private long baseDelaySeconds;
    private long maxDelaySeconds;

    public RetryPolicy(
            @Value("${resilienttasker.scheduler.retry.base-delay-seconds:2}") long baseDelaySeconds,
            @Value("${resilienttasker.scheduler.retry.max-delay-seconds:30}") long maxDelaySeconds) {
        this.baseDelaySeconds = Math.max(0, baseDelaySeconds);
        this.maxDelaySeconds = Math.max(this.baseDelaySeconds, maxDelaySeconds);
    }

    public void setBaseDelaySeconds(long baseDelaySeconds) {
        this.baseDelaySeconds = Math.max(0, baseDelaySeconds);
    }

    public void setMaxDelaySeconds(long maxDelaySeconds) {
        this.maxDelaySeconds = Math.max(0, maxDelaySeconds);
    }

    public long getBaseDelaySeconds() {
        return baseDelaySeconds;
    }

    public long getMaxDelaySeconds() {
        return maxDelaySeconds;
    }

    /**
     * Determines if a task can be retried.
     * maxRetries = 2 means at most 3 total attempts (initial attempt + 2 retries).
     * If attemptCount <= maxRetries, another attempt is allowed.
     */
    public boolean canRetry(int attemptCount, int maxRetries) {
        return attemptCount <= maxRetries;
    }

    /**
     * Computes the exponential backoff delay in seconds:
     * delay = min(maxDelay, baseDelay * 2^(attempt - 1))
     */
    public long calculateDelaySeconds(int attemptCount) {
        long effectiveMax = Math.max(baseDelaySeconds, maxDelaySeconds);
        if (attemptCount <= 1) {
            return Math.min(baseDelaySeconds, effectiveMax);
        }
        int shift = Math.min(attemptCount - 1, 30);
        BigInteger delay = BigInteger.valueOf(baseDelaySeconds).shiftLeft(shift);
        BigInteger capped = delay.min(BigInteger.valueOf(effectiveMax));
        return capped.longValue();
    }

    public Instant calculateNextRetryAt(int attemptCount, Instant fromTime) {
        long delaySeconds = calculateDelaySeconds(attemptCount);
        return fromTime.plusSeconds(delaySeconds).truncatedTo(ChronoUnit.MILLIS);
    }
}

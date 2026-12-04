package com.resilienttasker.model;

import com.resilienttasker.model.enums.Priority;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight, thread-safe in-memory item stored in the PriorityBlockingQueue.
 * Enforces strict Priority ordering (HIGH before MEDIUM before LOW) and
 * preserves deterministic FIFO ordering for items with the same priority.
 */
public class QueuedTaskItem implements Comparable<QueuedTaskItem> {

    private static final AtomicLong SEQUENCE_GENERATOR = new AtomicLong(0);

    private final Long executionId;
    private final Long jobId;
    private final Priority priority;
    private final Instant scheduledFor;
    private final long queuedTimestamp;
    private final long sequenceNumber;

    public QueuedTaskItem(Long executionId, Long jobId, Priority priority, Instant scheduledFor) {
        this.executionId = executionId;
        this.jobId = jobId;
        this.priority = priority != null ? priority : Priority.MEDIUM;
        this.scheduledFor = scheduledFor != null ? scheduledFor : Instant.now();
        this.queuedTimestamp = System.currentTimeMillis();
        this.sequenceNumber = SEQUENCE_GENERATOR.getAndIncrement();
    }

    public Long getExecutionId() {
        return executionId;
    }

    public Long getJobId() {
        return jobId;
    }

    public Priority getPriority() {
        return priority;
    }

    public Instant getScheduledFor() {
        return scheduledFor;
    }

    public long getQueuedTimestamp() {
        return queuedTimestamp;
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    @Override
    public int compareTo(QueuedTaskItem other) {
        if (other == null) {
            return -1;
        }
        // 1. Priority order: HIGH (1) < MEDIUM (2) < LOW (3)
        int priorityComparison = Integer.compare(this.priority.getLevel(), other.priority.getLevel());
        if (priorityComparison != 0) {
            return priorityComparison;
        }

        // 2. Scheduled time (earlier scheduled time first)
        int scheduledComparison = this.scheduledFor.compareTo(other.scheduledFor);
        if (scheduledComparison != 0) {
            return scheduledComparison;
        }

        // 3. FIFO order based on insertion timestamp
        int timeComparison = Long.compare(this.queuedTimestamp, other.queuedTimestamp);
        if (timeComparison != 0) {
            return timeComparison;
        }

        // 4. Stable tie-breaker sequence counter
        return Long.compare(this.sequenceNumber, other.sequenceNumber);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        QueuedTaskItem that = (QueuedTaskItem) o;
        return Objects.equals(executionId, that.executionId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(executionId);
    }

    @Override
    public String toString() {
        return "QueuedTaskItem{" +
                "executionId=" + executionId +
                ", jobId=" + jobId +
                ", priority=" + priority +
                ", scheduledFor=" + scheduledFor +
                ", seq=" + sequenceNumber +
                '}';
    }
}

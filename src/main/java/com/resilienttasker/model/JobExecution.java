package com.resilienttasker.model;

import com.resilienttasker.model.enums.ExecutionStatus;
import com.resilienttasker.model.enums.Priority;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Tracks an individual execution attempt/run of a Job.
 * Provides fault-tolerant tracking of attempts, worker assignment, and terminal status.
 */
@Entity
@Table(name = "job_executions",
       uniqueConstraints = {
           @UniqueConstraint(name = "uk_job_scheduled_occurrence", columnNames = {"job_id", "scheduled_for"})
       },
       indexes = {
           @Index(name = "idx_exec_status", columnList = "status"),
           @Index(name = "idx_exec_next_retry", columnList = "nextRetryAt, status"),
           @Index(name = "idx_exec_job_id", columnList = "job_id")
       })
public class JobExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER)
    @JoinColumn(name = "job_id", nullable = false)
    private Job job;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExecutionStatus status = ExecutionStatus.QUEUED;

    @Column(name = "scheduled_for", nullable = false)
    private Instant scheduledFor;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Column(name = "assigned_worker_id", length = 50)
    private String assignedWorkerId;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public JobExecution() {
    }

    public JobExecution(Job job, Instant scheduledFor) {
        this.job = job;
        this.scheduledFor = scheduledFor;
        this.status = ExecutionStatus.QUEUED;
        this.attemptCount = 0;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.scheduledFor == null) {
            this.scheduledFor = this.createdAt;
        } else {
            this.scheduledFor = this.scheduledFor.truncatedTo(ChronoUnit.MILLIS);
        }
    }

    public Priority getPriority() {
        return job != null ? job.getPriority() : Priority.MEDIUM;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Job getJob() {
        return job;
    }

    public void setJob(Job job) {
        this.job = job;
    }

    public ExecutionStatus getStatus() {
        return status;
    }

    public void setStatus(ExecutionStatus status) {
        this.status = status;
    }

    public Instant getScheduledFor() {
        return scheduledFor;
    }

    public void setScheduledFor(Instant scheduledFor) {
        this.scheduledFor = scheduledFor;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(int attemptCount) {
        this.attemptCount = attemptCount;
    }

    public Instant getNextRetryAt() {
        return nextRetryAt;
    }

    public void setNextRetryAt(Instant nextRetryAt) {
        this.nextRetryAt = nextRetryAt;
    }

    public String getAssignedWorkerId() {
        return assignedWorkerId;
    }

    public void setAssignedWorkerId(String assignedWorkerId) {
        this.assignedWorkerId = assignedWorkerId;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

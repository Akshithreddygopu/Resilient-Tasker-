package com.resilienttasker.model;

import com.resilienttasker.model.enums.EventType;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * Audit log recording lifecycle transitions, assignments, retries, and errors.
 */
@Entity
@Table(name = "task_events", indexes = {
    @Index(name = "idx_event_exec_id", columnList = "job_execution_id"),
    @Index(name = "idx_event_created_at", columnList = "created_at DESC")
})
public class TaskEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_execution_id")
    private Long jobExecutionId;

    @Column(name = "job_id")
    private Long jobId;

    @Column(name = "worker_id", length = 50)
    private String workerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private EventType eventType;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public TaskEvent() {
    }

    public TaskEvent(Long jobExecutionId, Long jobId, String workerId, EventType eventType, String message) {
        this.jobExecutionId = jobExecutionId;
        this.jobId = jobId;
        this.workerId = workerId;
        this.eventType = eventType;
        this.message = message;
        this.createdAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getJobExecutionId() {
        return jobExecutionId;
    }

    public void setJobExecutionId(Long jobExecutionId) {
        this.jobExecutionId = jobExecutionId;
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }

    public String getWorkerId() {
        return workerId;
    }

    public void setWorkerId(String workerId) {
        this.workerId = workerId;
    }

    public EventType getEventType() {
        return eventType;
    }

    public void setEventType(EventType eventType) {
        this.eventType = eventType;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

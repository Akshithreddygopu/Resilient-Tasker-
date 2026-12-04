package com.resilienttasker.model;

import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Represents the persistent definition and scheduling configuration of a Job.
 * Executions of this job are tracked separately in {@link JobExecution}.
 */
@Entity
@Table(name = "jobs", indexes = {
    @Index(name = "idx_job_next_run", columnList = "nextRunAt, enabled"),
    @Index(name = "idx_job_priority", columnList = "priority")
})
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Job name is required")
    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @NotNull(message = "Priority is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority = Priority.MEDIUM;

    @NotNull(message = "Task type is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TaskType taskType = TaskType.SUCCESS;

    @NotNull(message = "Schedule type is required")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ScheduleType scheduleType = ScheduleType.IMMEDIATE;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Min(value = 1, message = "Repeat interval must be at least 1 second")
    @Column(name = "repeat_interval_seconds")
    private Integer repeatIntervalSeconds;

    @Column(name = "next_run_at")
    private Instant nextRunAt;

    @Min(value = 0, message = "Max retries cannot be negative")
    @Column(name = "max_retries", nullable = false)
    private Integer maxRetries = 2;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Job() {
    }

    public Job(String name, String description, Priority priority, TaskType taskType,
               ScheduleType scheduleType, Instant scheduledAt, Integer repeatIntervalSeconds,
               Integer maxRetries, boolean enabled) {
        this.name = name;
        this.description = description;
        this.priority = priority;
        this.taskType = taskType;
        this.scheduleType = scheduleType;
        this.scheduledAt = scheduledAt;
        this.repeatIntervalSeconds = repeatIntervalSeconds;
        this.maxRetries = maxRetries != null ? maxRetries : 2;
        this.enabled = enabled;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        this.createdAt = now;
        this.updatedAt = now;
        if (this.scheduledAt != null) {
            this.scheduledAt = this.scheduledAt.truncatedTo(ChronoUnit.MILLIS);
        }
        if (this.nextRunAt == null) {
            if (this.scheduleType == ScheduleType.IMMEDIATE) {
                this.nextRunAt = this.createdAt;
            } else if (this.scheduleType == ScheduleType.ONE_TIME) {
                this.nextRunAt = this.scheduledAt;
            } else if (this.scheduleType == ScheduleType.RECURRING_INTERVAL) {
                // If recurring and scheduledAt specified, use that, else run immediately
                this.nextRunAt = (this.scheduledAt != null) ? this.scheduledAt : this.createdAt;
            }
        } else {
            this.nextRunAt = this.nextRunAt.truncatedTo(ChronoUnit.MILLIS);
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        if (this.nextRunAt != null) {
            this.nextRunAt = this.nextRunAt.truncatedTo(ChronoUnit.MILLIS);
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Priority getPriority() {
        return priority;
    }

    public void setPriority(Priority priority) {
        this.priority = priority;
    }

    public TaskType getTaskType() {
        return taskType;
    }

    public void setTaskType(TaskType taskType) {
        this.taskType = taskType;
    }

    public ScheduleType getScheduleType() {
        return scheduleType;
    }

    public void setScheduleType(ScheduleType scheduleType) {
        this.scheduleType = scheduleType;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(Instant scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public Integer getRepeatIntervalSeconds() {
        return repeatIntervalSeconds;
    }

    public void setRepeatIntervalSeconds(Integer repeatIntervalSeconds) {
        this.repeatIntervalSeconds = repeatIntervalSeconds;
    }

    public Instant getNextRunAt() {
        return nextRunAt;
    }

    public void setNextRunAt(Instant nextRunAt) {
        this.nextRunAt = nextRunAt;
    }

    public Integer getMaxRetries() {
        return maxRetries;
    }

    public void setMaxRetries(Integer maxRetries) {
        this.maxRetries = maxRetries;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}

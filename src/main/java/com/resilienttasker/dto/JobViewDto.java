package com.resilienttasker.dto;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.enums.ExecutionStatus;
import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
import java.time.Instant;

public class JobViewDto {

    private Long id;
    private String name;
    private String description;
    private Priority priority;
    private TaskType taskType;
    private ScheduleType scheduleType;
    private Instant scheduledAt;
    private Integer repeatIntervalSeconds;
    private Instant nextRunAt;
    private Integer maxRetries;
    private boolean enabled;
    private Instant createdAt;
    private Instant updatedAt;
    private String latestStatus;

    public static JobViewDto from(Job job, ExecutionStatus latestExecutionStatus) {
        JobViewDto dto = new JobViewDto();
        dto.id = job.getId();
        dto.name = job.getName();
        dto.description = job.getDescription();
        dto.priority = job.getPriority();
        dto.taskType = job.getTaskType();
        dto.scheduleType = job.getScheduleType();
        dto.scheduledAt = job.getScheduledAt();
        dto.repeatIntervalSeconds = job.getRepeatIntervalSeconds();
        dto.nextRunAt = job.getNextRunAt();
        dto.maxRetries = job.getMaxRetries();
        dto.enabled = job.isEnabled();
        dto.createdAt = job.getCreatedAt();
        dto.updatedAt = job.getUpdatedAt();
        dto.latestStatus = latestExecutionStatus != null ? latestExecutionStatus.name() : "NONE";
        return dto;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Priority getPriority() {
        return priority;
    }

    public TaskType getTaskType() {
        return taskType;
    }

    public ScheduleType getScheduleType() {
        return scheduleType;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public Integer getRepeatIntervalSeconds() {
        return repeatIntervalSeconds;
    }

    public Instant getNextRunAt() {
        return nextRunAt;
    }

    public Integer getMaxRetries() {
        return maxRetries;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getLatestStatus() {
        return latestStatus;
    }
}

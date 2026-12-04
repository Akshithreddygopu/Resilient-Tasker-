package com.resilienttasker.service;

import com.resilienttasker.dto.DashboardSummaryDto;
import com.resilienttasker.dto.JobCreateRequest;
import com.resilienttasker.dto.JobViewDto;
import com.resilienttasker.exception.ValidationException;
import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.enums.*;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.JobRepository;
import com.resilienttasker.repository.TaskEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Service
public class JobService {

    private static final Logger log = LoggerFactory.getLogger(JobService.class);

    private final JobRepository jobRepository;
    private final JobExecutionRepository executionRepository;
    private final TaskEventRepository eventRepository;

    public JobService(JobRepository jobRepository,
                      JobExecutionRepository executionRepository,
                      TaskEventRepository eventRepository) {
        this.jobRepository = jobRepository;
        this.executionRepository = executionRepository;
        this.eventRepository = eventRepository;
    }

    public List<Job> getAllJobs() {
        return jobRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<JobViewDto> getAllJobsWithLatestStatus() {
        return jobRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(job -> {
                    ExecutionStatus latest = executionRepository.findTopByJobIdOrderByCreatedAtDesc(job.getId())
                            .map(JobExecution::getStatus)
                            .orElse(null);
                    return JobViewDto.from(job, latest);
                })
                .toList();
    }

    public Optional<Job> getJobById(Long id) {
        return jobRepository.findById(id);
    }

    public List<JobExecution> getAllExecutions() {
        return executionRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<TaskEvent> getRecentEvents() {
        return eventRepository.findTop100ByOrderByCreatedAtDesc();
    }

    public void populateMetrics(DashboardSummaryDto summary) {
        summary.setTotalJobs(jobRepository.count());
        summary.setQueuedCount(executionRepository.countByStatus(ExecutionStatus.QUEUED)
                + executionRepository.countByStatus(ExecutionStatus.RETRY_WAIT));
        summary.setRunningCount(executionRepository.countByStatus(ExecutionStatus.RUNNING));
        summary.setCompletedCount(executionRepository.countByStatus(ExecutionStatus.COMPLETED));
        summary.setFailedCount(executionRepository.countByStatus(ExecutionStatus.FAILED));
        summary.setRetriesCount(executionRepository.countByAttemptCountGreaterThan(1));

        Double avgDuration = executionRepository.calculateAverageDurationSeconds();
        summary.setAverageDurationSeconds(avgDuration != null ? Math.round(avgDuration * 10.0) / 10.0 : 0.0);
    }

    @Transactional
    public Job createJob(JobCreateRequest request) {
        validateJobRequest(request);

        Instant scheduledInstant = null;
        if (request.getScheduleType() == ScheduleType.ONE_TIME && request.getScheduledDateTime() != null) {
            scheduledInstant = request.getScheduledDateTime()
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .truncatedTo(ChronoUnit.MILLIS);
        }

        String trimmedDescription = request.getDescription() != null ? request.getDescription().trim() : null;
        Integer repeatInterval = request.getScheduleType() == ScheduleType.RECURRING_INTERVAL
                ? request.getRepeatIntervalSeconds()
                : null;

        Job job = new Job(
                request.getName().trim(),
                trimmedDescription,
                request.getPriority(),
                request.getTaskType(),
                request.getScheduleType(),
                scheduledInstant,
                repeatInterval,
                request.getMaxRetries(),
                request.isEnabled()
        );

        Job saved = jobRepository.save(job);

        eventRepository.save(new TaskEvent(
                null,
                saved.getId(),
                null,
                EventType.JOB_CREATED,
                String.format("Job '%s' created (Priority: %s, Schedule: %s, Task: %s)",
                        saved.getName(), saved.getPriority(), saved.getScheduleType(), saved.getTaskType())
        ));

        log.info("Job #{} ('{}') created successfully", saved.getId(), saved.getName());
        return saved;
    }

    @Transactional
    public void toggleJobEnabled(Long jobId) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ValidationException("Job not found with id: " + jobId));
        boolean newEnabled = !job.isEnabled();
        job.setEnabled(newEnabled);

        // If re-enabling a recurring job whose nextRunAt was cleared while disabled, restore nextRunAt
        if (newEnabled && job.getScheduleType() == ScheduleType.RECURRING_INTERVAL
                && job.getNextRunAt() == null
                && !executionRepository.hasActiveExecutionForJob(jobId)) {
            int interval = job.getRepeatIntervalSeconds() != null ? job.getRepeatIntervalSeconds() : 60;
            Instant nextRun = Instant.now().truncatedTo(ChronoUnit.MILLIS).plusSeconds(interval);
            job.setNextRunAt(nextRun);
            eventRepository.save(new TaskEvent(
                    null,
                    job.getId(),
                    null,
                    EventType.JOB_SCHEDULED,
                    String.format("Re-enabled recurring job '%s'; next occurrence scheduled for %s", job.getName(), nextRun)
            ));
        }

        jobRepository.save(job);
        log.info("Job #{} enabled state changed to {}", jobId, job.isEnabled());
    }

    @Transactional
    public void deleteJob(Long jobId) {
        if (!jobRepository.existsById(jobId)) {
            throw new ValidationException("Job not found with id: " + jobId);
        }
        if (executionRepository.existsByJobIdAndStatusIn(jobId, List.of(ExecutionStatus.RUNNING))) {
            throw new ValidationException("Cannot delete job #" + jobId + " while an execution is currently RUNNING");
        }

        List<JobExecution> executions = executionRepository.findByJobIdOrderByCreatedAtDesc(jobId);
        for (JobExecution exec : executions) {
            List<TaskEvent> events = eventRepository.findByJobExecutionIdOrderByCreatedAtAsc(exec.getId());
            eventRepository.deleteAll(events);
            executionRepository.delete(exec);
        }
        eventRepository.deleteByJobId(jobId);
        jobRepository.deleteById(jobId);
        log.info("Job #{} and its execution history deleted", jobId);
    }

    /**
     * Seeds initial demo jobs for testing all core behaviors
     * without duplicating demo jobs if they already exist.
     *
     * @return number of newly created demo jobs
     */
    @Transactional
    public int seedDemoJobs() {
        List<Job> demoTemplates = List.of(
                new Job("Fast Success Task", "Demonstrates quick completion",
                        Priority.HIGH, TaskType.SUCCESS, ScheduleType.IMMEDIATE, null, null, 2, true),
                new Job("Transient Network Flake", "Fails once and then succeeds on retry",
                        Priority.HIGH, TaskType.FAIL_ONCE, ScheduleType.IMMEDIATE, null, null, 2, true),
                new Job("Persistent Outage Task", "Exhausts all 3 attempts and fails safely",
                        Priority.MEDIUM, TaskType.ALWAYS_FAIL, ScheduleType.IMMEDIATE, null, null, 2, true),
                new Job("Recurring Heartbeat Sync", "Runs every 15 seconds without overlapping",
                        Priority.LOW, TaskType.SUCCESS, ScheduleType.RECURRING_INTERVAL, null, 15, 2, true),
                new Job("Heavy Compute Task", "Runs for 3.5s to display BUSY worker concurrency",
                        Priority.MEDIUM, TaskType.SLOW, ScheduleType.IMMEDIATE, null, null, 2, true)
        );

        int createdCount = 0;
        for (Job demo : demoTemplates) {
            if (!jobRepository.existsByName(demo.getName())) {
                Job saved = jobRepository.save(demo);
                eventRepository.save(new TaskEvent(
                        null,
                        saved.getId(),
                        null,
                        EventType.JOB_CREATED,
                        String.format("Demo job '%s' created (Priority: %s, Schedule: %s, Task: %s)",
                                saved.getName(), saved.getPriority(), saved.getScheduleType(), saved.getTaskType())
                ));
                createdCount++;
            }
        }

        if (createdCount == 0) {
            log.info("Demo jobs already exist. Skipping duplicate demo seeding.");
        } else {
            log.info("Successfully seeded {} demo jobs.", createdCount);
        }
        return createdCount;
    }

    private void validateJobRequest(JobCreateRequest req) {
        if (req == null) {
            throw new ValidationException("Job request cannot be null");
        }
        if (req.getName() == null || req.getName().trim().isEmpty()) {
            throw new ValidationException("Job name cannot be blank");
        }
        if (req.getName().trim().length() > 100) {
            throw new ValidationException("Job name cannot exceed 100 characters");
        }
        if (req.getDescription() != null && req.getDescription().length() > 500) {
            throw new ValidationException("Job description cannot exceed 500 characters");
        }
        if (req.getPriority() == null) {
            throw new ValidationException("Priority is required");
        }
        if (req.getTaskType() == null) {
            throw new ValidationException("Task type is required");
        }
        if (req.getScheduleType() == null) {
            throw new ValidationException("Schedule type is required");
        }
        if (req.getMaxRetries() == null || req.getMaxRetries() < 0) {
            throw new ValidationException("Max retries cannot be negative");
        }
        if (req.getScheduleType() == ScheduleType.ONE_TIME) {
            if (req.getScheduledDateTime() == null) {
                throw new ValidationException("Scheduled date/time is required for ONE_TIME jobs");
            }
            if (req.getScheduledDateTime().isBefore(LocalDateTime.now().minusMinutes(1))) {
                throw new ValidationException("Scheduled date/time cannot be in the past");
            }
        }
        if (req.getScheduleType() == ScheduleType.RECURRING_INTERVAL) {
            if (req.getRepeatIntervalSeconds() == null || req.getRepeatIntervalSeconds() <= 0) {
                throw new ValidationException("Repeat interval must be a positive number of seconds");
            }
        }
    }
}

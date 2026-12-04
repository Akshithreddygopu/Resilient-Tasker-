package com.resilienttasker.service;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.enums.EventType;
import com.resilienttasker.model.enums.ExecutionStatus;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.JobRepository;
import com.resilienttasker.repository.TaskEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Handles transactional state transitions for JobExecutions and ensures
 * that database transactions are short and NEVER kept open while tasks are executing.
 */
@Service
public class ExecutionService {

    private static final Logger log = LoggerFactory.getLogger(ExecutionService.class);

    private final JobRepository jobRepository;
    private final JobExecutionRepository executionRepository;
    private final TaskEventRepository eventRepository;
    private final RetryPolicy retryPolicy;

    public ExecutionService(JobRepository jobRepository,
                            JobExecutionRepository executionRepository,
                            TaskEventRepository eventRepository,
                            RetryPolicy retryPolicy) {
        this.jobRepository = jobRepository;
        this.executionRepository = executionRepository;
        this.eventRepository = eventRepository;
        this.retryPolicy = retryPolicy;
    }

    /**
     * Atomically claims an execution for a worker.
     * Prevents duplicate execution even if polled multiple times.
     */
    @Transactional
    public JobExecution claimAndStartExecution(Long executionId, String workerId) {
        Optional<JobExecution> opt = executionRepository.findById(executionId);
        if (opt.isEmpty()) {
            return null;
        }

        JobExecution execution = opt.get();
        // Only allow transition from QUEUED or RETRY_WAIT
        if (execution.getStatus() != ExecutionStatus.QUEUED && execution.getStatus() != ExecutionStatus.RETRY_WAIT) {
            log.warn("Execution #{} is already in state {}, claim rejected for {}",
                    executionId, execution.getStatus(), workerId);
            return null;
        }

        execution.setStatus(ExecutionStatus.RUNNING);
        execution.setAttemptCount(execution.getAttemptCount() + 1);
        execution.setAssignedWorkerId(workerId);
        execution.setStartedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        executionRepository.save(execution);

        eventRepository.save(new TaskEvent(
                execution.getId(),
                execution.getJob().getId(),
                workerId,
                EventType.TASK_ASSIGNED,
                String.format("Execution #%d assigned to %s", execution.getId(), workerId)
        ));

        EventType eventType = execution.getAttemptCount() > 1 ? EventType.RETRY_STARTED : EventType.TASK_STARTED;
        String message = String.format("Task attempt %d started on %s", execution.getAttemptCount(), workerId);
        eventRepository.save(new TaskEvent(execution.getId(), execution.getJob().getId(), workerId, eventType, message));

        log.info("Execution #{} claimed by {} (Attempt #{})", executionId, workerId, execution.getAttemptCount());
        return execution;
    }

    /**
     * Handles successful completion in a short transaction.
     */
    @Transactional
    public void handleExecutionSuccess(Long executionId, String workerId) {
        Optional<JobExecution> opt = executionRepository.findById(executionId);
        if (opt.isEmpty()) return;

        JobExecution execution = opt.get();
        if (execution.getStatus() != ExecutionStatus.RUNNING) {
            log.warn("Execution #{} is in state {}, ignoring duplicate success transition", executionId, execution.getStatus());
            return;
        }

        execution.setStatus(ExecutionStatus.COMPLETED);
        execution.setCompletedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        executionRepository.save(execution);

        eventRepository.save(new TaskEvent(
                execution.getId(),
                execution.getJob().getId(),
                workerId,
                EventType.TASK_SUCCEEDED,
                String.format("Task completed successfully on %s (Attempt %d)", workerId, execution.getAttemptCount())
        ));

        // For recurring jobs: schedule the next occurrence only after terminal state is reached
        scheduleNextOccurrenceIfRecurring(execution.getJob());
    }

    /**
     * Handles execution failure, evaluates retry policy, and sets nextRetryAt or terminal FAILED.
     */
    @Transactional
    public void handleExecutionFailure(Long executionId, String workerId, Throwable error) {
        Optional<JobExecution> opt = executionRepository.findById(executionId);
        if (opt.isEmpty()) return;

        JobExecution execution = opt.get();
        if (execution.getStatus() != ExecutionStatus.RUNNING) {
            log.warn("Execution #{} is in state {}, ignoring duplicate failure transition", executionId, execution.getStatus());
            return;
        }

        Job job = execution.getJob();

        String rawError = error != null && error.getMessage() != null ? error.getMessage() : "Unknown execution failure";
        String truncatedError = rawError.length() > 950 ? rawError.substring(0, 950) + "..." : rawError;
        execution.setLastError(truncatedError);

        boolean eligibleForRetry = retryPolicy.canRetry(execution.getAttemptCount(), job.getMaxRetries());

        if (eligibleForRetry) {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            Instant nextRetry = retryPolicy.calculateNextRetryAt(execution.getAttemptCount(), now);
            execution.setStatus(ExecutionStatus.RETRY_WAIT);
            execution.setNextRetryAt(nextRetry);
            executionRepository.save(execution);

            eventRepository.save(new TaskEvent(
                    execution.getId(),
                    job.getId(),
                    workerId,
                    EventType.RETRY_SCHEDULED,
                    String.format("Attempt %d failed: %s. Retry #%d scheduled for %s",
                            execution.getAttemptCount(), truncatedError, execution.getAttemptCount(), nextRetry)
            ));
            log.warn("Execution #{} failed attempt #{}. Retry scheduled at {}", executionId, execution.getAttemptCount(), nextRetry);
        } else {
            execution.setStatus(ExecutionStatus.FAILED);
            execution.setCompletedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
            executionRepository.save(execution);

            eventRepository.save(new TaskEvent(
                    execution.getId(),
                    job.getId(),
                    workerId,
                    EventType.TASK_FAILED,
                    String.format("Task FAILED after %d attempts (max retries: %d). Final error: %s",
                            execution.getAttemptCount(), job.getMaxRetries(), truncatedError)
            ));
            log.error("Execution #{} permanently FAILED after {} attempts", executionId, execution.getAttemptCount());

            // Recurring job also schedules next occurrence on terminal FAILED
            scheduleNextOccurrenceIfRecurring(job);
        }
    }

    /**
     * Reverts an execution back to QUEUED if submission to the worker ExecutorService failed.
     */
    @Transactional
    public void revertClaimedToQueued(Long executionId, String reason) {
        Optional<JobExecution> opt = executionRepository.findById(executionId);
        if (opt.isEmpty()) return;

        JobExecution execution = opt.get();
        if (execution.getStatus() == ExecutionStatus.RUNNING) {
            execution.setStatus(ExecutionStatus.QUEUED);
            execution.setAttemptCount(Math.max(0, execution.getAttemptCount() - 1));
            execution.setAssignedWorkerId(null);
            execution.setLastError(reason);
            executionRepository.save(execution);
        }
    }

    private void scheduleNextOccurrenceIfRecurring(Job job) {
        if (job != null && job.isEnabled() && job.getScheduleType() == ScheduleType.RECURRING_INTERVAL) {
            int interval = job.getRepeatIntervalSeconds() != null ? job.getRepeatIntervalSeconds() : 60;
            Instant nextRun = Instant.now().truncatedTo(ChronoUnit.MILLIS).plusSeconds(interval);
            job.setNextRunAt(nextRun);
            jobRepository.save(job);

            eventRepository.save(new TaskEvent(
                    null,
                    job.getId(),
                    null,
                    EventType.JOB_SCHEDULED,
                    String.format("Next recurring occurrence for job '%s' scheduled for %s (+%ds)",
                            job.getName(), nextRun, interval)
            ));
            log.info("Scheduled next occurrence for recurring job '{}' at {}", job.getName(), nextRun);
        }
    }
}

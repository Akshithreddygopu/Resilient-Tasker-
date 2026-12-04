package com.resilienttasker.service;

import com.resilienttasker.exception.ValidationException;
import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.QueuedTaskItem;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.WorkerNode;
import com.resilienttasker.model.enums.*;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.JobRepository;
import com.resilienttasker.repository.TaskEventRepository;
import com.resilienttasker.task.TaskHandler;
import com.resilienttasker.task.TaskHandlerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.RejectedExecutionException;

/**
 * Core Scheduling Engine:
 * - Executes periodic ticks to discover due jobs and due retries.
 * - Enforces Priority scheduling (HIGH > MEDIUM > LOW) and FIFO order in PriorityBlockingQueue.
 * - Dispatches work concurrently across the 3 simulated workers.
 * - Enforces zero overlapping runs for recurring jobs.
 * - Provides Start, Pause, and Resume controls.
 */
@Service
public class SchedulerService {

    private static final Logger log = LoggerFactory.getLogger(SchedulerService.class);

    private final JobRepository jobRepository;
    private final JobExecutionRepository executionRepository;
    private final TaskEventRepository eventRepository;
    private final WorkerManager workerManager;
    private final ExecutionService executionService;
    private final TaskHandlerRegistry taskHandlerRegistry;
    private final ExecutorService workerExecutor;
    private final TransactionTemplate transactionTemplate;

    private final PriorityBlockingQueue<QueuedTaskItem> executionQueue = new PriorityBlockingQueue<>();
    private final Set<Long> inMemoryQueuedIds = ConcurrentHashMap.newKeySet();
    private final Object dispatchLock = new Object();

    private volatile SchedulerState schedulerState = SchedulerState.RUNNING;

    public SchedulerService(JobRepository jobRepository,
                            JobExecutionRepository executionRepository,
                            TaskEventRepository eventRepository,
                            WorkerManager workerManager,
                            ExecutionService executionService,
                            TaskHandlerRegistry taskHandlerRegistry,
                            @Qualifier("workerExecutorService") ExecutorService workerExecutor,
                            TransactionTemplate transactionTemplate) {
        this.jobRepository = jobRepository;
        this.executionRepository = executionRepository;
        this.eventRepository = eventRepository;
        this.workerManager = workerManager;
        this.executionService = executionService;
        this.taskHandlerRegistry = taskHandlerRegistry;
        this.workerExecutor = workerExecutor;
        this.transactionTemplate = transactionTemplate;
    }

    public SchedulerState getSchedulerState() {
        return schedulerState;
    }

    public synchronized void pause() {
        if (this.schedulerState != SchedulerState.PAUSED) {
            this.schedulerState = SchedulerState.PAUSED;
            eventRepository.save(new TaskEvent(null, null, null, EventType.SCHEDULER_PAUSED, "Scheduler was PAUSED by user"));
            log.info("Scheduler paused.");
        }
    }

    public synchronized void resume() {
        if (this.schedulerState != SchedulerState.RUNNING) {
            this.schedulerState = SchedulerState.RUNNING;
            eventRepository.save(new TaskEvent(null, null, null, EventType.SCHEDULER_RESUMED, "Scheduler was RESUMED by user"));
            log.info("Scheduler resumed.");
        }
    }

    public int getQueueSize() {
        return executionQueue.size();
    }

    public PriorityBlockingQueue<QueuedTaskItem> getExecutionQueue() {
        return executionQueue;
    }

    /**
     * Periodic Scheduler Tick running every 1 second.
     */
    @Scheduled(fixedDelayString = "${resilienttasker.scheduler.tick-interval-ms:1000}")
    public void schedulerTick() {
        if (schedulerState == SchedulerState.PAUSED) {
            return;
        }

        try {
            // 1. Process due jobs from database
            pollAndQueueDueJobs();

            // 2. Process due retries whose backoff delay has elapsed
            pollAndQueueDueRetries();

            // 3. Dispatch ready items from priority queue to available workers
            dispatchReadyTasks();
        } catch (Exception ex) {
            log.error("Unexpected error in scheduler tick", ex);
        }
    }

    public void pollAndQueueDueJobs() {
        List<JobExecution> newlyQueued = transactionTemplate.execute(status -> {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            List<Job> dueJobs = jobRepository.findByEnabledTrueAndNextRunAtLessThanEqualOrderByPriorityAsc(now);
            List<JobExecution> created = new ArrayList<>();

            for (Job job : dueJobs) {
                // Guarantee no overlapping runs for the same job
                if (executionRepository.hasActiveExecutionForJob(job.getId())) {
                    continue;
                }

                Instant scheduledFor = (job.getNextRunAt() != null ? job.getNextRunAt() : now)
                        .truncatedTo(ChronoUnit.MILLIS);

                // Prevent duplicate records for the exact same scheduled occurrence
                if (executionRepository.existsByJobIdAndScheduledFor(job.getId(), scheduledFor)) {
                    if (job.getScheduleType() == ScheduleType.RECURRING_INTERVAL) {
                        int interval = job.getRepeatIntervalSeconds() != null ? job.getRepeatIntervalSeconds() : 60;
                        job.setNextRunAt(now.plusSeconds(interval));
                    } else {
                        job.setNextRunAt(null);
                    }
                    jobRepository.save(job);
                    continue;
                }

                JobExecution execution = new JobExecution(job, scheduledFor);
                execution.setStatus(ExecutionStatus.QUEUED);
                JobExecution savedExecution = executionRepository.save(execution);

                eventRepository.save(new TaskEvent(
                        savedExecution.getId(),
                        job.getId(),
                        null,
                        EventType.JOB_QUEUED,
                        String.format("Job '%s' queued for execution (Scheduled for: %s)", job.getName(), scheduledFor)
                ));

                // Clear nextRunAt until current run reaches terminal state (for recurring) or completes
                job.setNextRunAt(null);
                jobRepository.save(job);

                created.add(savedExecution);
            }
            return created;
        });

        // Enqueue into in-memory PriorityBlockingQueue ONLY AFTER the DB transaction has committed
        if (newlyQueued != null) {
            for (JobExecution exec : newlyQueued) {
                enqueueItem(exec);
            }
        }
    }

    public void pollAndQueueDueRetries() {
        List<JobExecution> queuedRetries = transactionTemplate.execute(status -> {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            List<JobExecution> dueRetries = executionRepository.findByStatusAndNextRetryAtLessThanEqual(
                    ExecutionStatus.RETRY_WAIT, now);
            List<JobExecution> transitioned = new ArrayList<>();

            for (JobExecution retry : dueRetries) {
                retry.setStatus(ExecutionStatus.QUEUED);
                retry.setNextRetryAt(null);
                JobExecution savedRetry = executionRepository.save(retry);

                eventRepository.save(new TaskEvent(
                        savedRetry.getId(),
                        savedRetry.getJob().getId(),
                        null,
                        EventType.JOB_QUEUED,
                        String.format("Retry #%d for job '%s' queued for dispatch",
                                savedRetry.getAttemptCount() + 1, savedRetry.getJob().getName())
                ));
                transitioned.add(savedRetry);
            }
            return transitioned;
        });

        // Enqueue ONLY AFTER commit so workers always see QUEUED status in DB
        if (queuedRetries != null) {
            for (JobExecution retry : queuedRetries) {
                enqueueItem(retry);
            }
        }
    }

    public synchronized void enqueueItem(JobExecution execution) {
        if (execution == null || execution.getId() == null) return;
        if (inMemoryQueuedIds.add(execution.getId())) {
            QueuedTaskItem item = new QueuedTaskItem(
                    execution.getId(),
                    execution.getJob().getId(),
                    execution.getJob().getPriority(),
                    execution.getScheduledFor()
            );
            executionQueue.offer(item);
            log.info("Enqueued execution #{} (Priority: {}) into in-memory queue", item.getExecutionId(), item.getPriority());
        }
    }

    private synchronized void requeueExistingItem(QueuedTaskItem item) {
        if (item == null || item.getExecutionId() == null) return;
        if (inMemoryQueuedIds.add(item.getExecutionId())) {
            executionQueue.offer(item);
        }
    }

    public synchronized void purgeJobFromQueue(Long jobId) {
        if (jobId == null) return;
        executionQueue.removeIf(item -> {
            if (jobId.equals(item.getJobId())) {
                inMemoryQueuedIds.remove(item.getExecutionId());
                return true;
            }
            return false;
        });
    }

    /**
     * Dispatches queued executions to eligible workers under dispatchLock
     * so concurrent calls never double-assign workers or drop items.
     */
    public void dispatchReadyTasks() {
        synchronized (dispatchLock) {
            while (schedulerState == SchedulerState.RUNNING && !executionQueue.isEmpty()) {
                if (!workerManager.hasAvailableWorker()) {
                    // No workers available; keep executions in queue and do not busy-wait
                    break;
                }

                QueuedTaskItem nextItem = executionQueue.poll();
                if (nextItem == null) {
                    break;
                }
                inMemoryQueuedIds.remove(nextItem.getExecutionId());

                JobExecution execution = executionRepository.findById(nextItem.getExecutionId()).orElse(null);
                if (execution == null || execution.getStatus() != ExecutionStatus.QUEUED) {
                    continue;
                }

                String previousWorker = execution.getAttemptCount() > 0 ? execution.getAssignedWorkerId() : null;
                WorkerNode selectedWorker = workerManager.reserveAvailableWorker(previousWorker, execution.getId());

                if (selectedWorker == null) {
                    // Re-insert the original item to preserve its FIFO sequence number
                    requeueExistingItem(nextItem);
                    break;
                }

                // Atomically claim execution in a short database transaction
                JobExecution claimed = executionService.claimAndStartExecution(execution.getId(), selectedWorker.getId());
                if (claimed == null) {
                    selectedWorker.cancelAssignment();
                    continue;
                }

                final Long execId = claimed.getId();
                final String workerId = selectedWorker.getId();
                final TaskType taskType = claimed.getJob().getTaskType();

                try {
                    workerExecutor.submit(() -> {
                        boolean succeeded = false;
                        try {
                            TaskHandler handler = taskHandlerRegistry.getHandler(taskType);
                            handler.execute(claimed);
                            executionService.handleExecutionSuccess(execId, workerId);
                            succeeded = true;
                        } catch (Throwable ex) {
                            log.error("Task failed on {} for execution #{}: {}", workerId, execId, ex.getMessage());
                            try {
                                executionService.handleExecutionFailure(execId, workerId, ex);
                            } catch (Exception persistEx) {
                                log.error("Failed to record execution failure for #{}", execId, persistEx);
                            }
                        } finally {
                            selectedWorker.releaseTask(succeeded);
                        }
                    });
                } catch (RejectedExecutionException rejEx) {
                    log.warn("Worker executor rejected execution #{} during shutdown", execId);
                    selectedWorker.cancelAssignment();
                    executionService.revertClaimedToQueued(execId, "Executor rejected submission during shutdown");
                    break;
                }
            }
        }
    }

    /**
     * Manually triggers a job immediately from the UI.
     */
    public void triggerJobImmediately(Long jobId) {
        JobExecution saved = transactionTemplate.execute(status -> {
            Job job = jobRepository.findById(jobId)
                    .orElseThrow(() -> new ValidationException("Job not found with id: " + jobId));

            Instant scheduledFor = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            while (executionRepository.existsByJobIdAndScheduledFor(job.getId(), scheduledFor)) {
                scheduledFor = scheduledFor.plusMillis(1);
            }

            JobExecution execution = new JobExecution(job, scheduledFor);
            execution.setStatus(ExecutionStatus.QUEUED);
            JobExecution persisted = executionRepository.save(execution);

            eventRepository.save(new TaskEvent(
                    persisted.getId(),
                    job.getId(),
                    null,
                    EventType.JOB_QUEUED,
                    String.format("Manual trigger invoked for job '%s'", job.getName())
            ));
            return persisted;
        });

        if (saved != null) {
            enqueueItem(saved);
        }
    }
}

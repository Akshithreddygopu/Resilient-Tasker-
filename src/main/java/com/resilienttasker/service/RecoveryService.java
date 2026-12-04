package com.resilienttasker.service;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.enums.EventType;
import com.resilienttasker.model.enums.ExecutionStatus;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.TaskEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.Collections;
import java.util.List;

/**
 * Handles graceful recovery after an application restart or crash.
 * 1. Resets executions interrupted in RUNNING status back to QUEUED.
 * 2. Commits the recovery transaction first, then reloads all persisted QUEUED
 *    executions into the in-memory PriorityBlockingQueue in FIFO order.
 * 3. Preserves RETRY_WAIT executions so their nextRetryAt schedule is honored.
 */
@Service
public class RecoveryService {

    private static final Logger log = LoggerFactory.getLogger(RecoveryService.class);

    private final JobExecutionRepository executionRepository;
    private final TaskEventRepository eventRepository;
    private final SchedulerService schedulerService;
    private final TransactionTemplate transactionTemplate;

    public RecoveryService(JobExecutionRepository executionRepository,
                           TaskEventRepository eventRepository,
                           SchedulerService schedulerService,
                           TransactionTemplate transactionTemplate) {
        this.executionRepository = executionRepository;
        this.eventRepository = eventRepository;
        this.schedulerService = schedulerService;
        this.transactionTemplate = transactionTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void performStartupRecovery() {
        log.info("Executing startup recovery checks...");

        RecoveryResult result = transactionTemplate.execute(status -> {
            // 1. Recover interrupted RUNNING executions
            List<JobExecution> interruptedExecutions = executionRepository.findByStatus(ExecutionStatus.RUNNING);
            int recoveredCount = 0;
            for (JobExecution exec : interruptedExecutions) {
                exec.setStatus(ExecutionStatus.QUEUED);
                exec.setAssignedWorkerId(null);
                executionRepository.save(exec);

                eventRepository.save(new TaskEvent(
                        exec.getId(),
                        exec.getJob().getId(),
                        null,
                        EventType.RECOVERY_PERFORMED,
                        String.format("Execution #%d was interrupted in RUNNING status during shutdown. Recovered to QUEUED.", exec.getId())
                ));
                recoveredCount++;
            }

            // 2. Fetch all persistent QUEUED executions in deterministic order
            List<JobExecution> queuedExecutions =
                    executionRepository.findByStatusOrderByScheduledForAscIdAsc(ExecutionStatus.QUEUED);
            return new RecoveryResult(recoveredCount, queuedExecutions);
        });

        // 3. Enqueue ONLY AFTER transaction commits so scheduler ticks always see QUEUED in DB
        if (result != null) {
            for (JobExecution queued : result.queuedExecutions()) {
                schedulerService.enqueueItem(queued);
            }
            log.info("Startup recovery complete: recovered {} interrupted RUNNING tasks, reloaded {} QUEUED tasks into memory queue.",
                    result.recoveredCount(), result.queuedExecutions().size());
        }
    }

    private record RecoveryResult(int recoveredCount, List<JobExecution> queuedExecutions) {
        RecoveryResult(int recoveredCount, List<JobExecution> queuedExecutions) {
            this.recoveredCount = recoveredCount;
            this.queuedExecutions = queuedExecutions != null ? queuedExecutions : Collections.emptyList();
        }
    }
}

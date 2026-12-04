package com.resilienttasker.service;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.enums.*;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.JobRepository;
import com.resilienttasker.repository.TaskEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class StartupRecoveryTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobExecutionRepository executionRepository;

    @Autowired
    private TaskEventRepository eventRepository;

    @Autowired
    private RecoveryService recoveryService;

    @Autowired
    private SchedulerService schedulerService;

    @Test
    @DisplayName("Req 11 & 12: Unfinished RUNNING executions are recovered to QUEUED and recovery event logged")
    void testStartupRecoveryRecoversRunningTasks() {
        Job job = new Job("Crash Recovery Job", "Desc", Priority.HIGH, TaskType.SLOW,
                ScheduleType.IMMEDIATE, null, null, 2, true);
        Job savedJob = jobRepository.save(job);

        // Simulate an execution that was left in RUNNING status when JVM was stopped/crashed
        JobExecution interruptedRun = new JobExecution(savedJob, Instant.now());
        interruptedRun.setStatus(ExecutionStatus.RUNNING);
        interruptedRun.setAssignedWorkerId("Worker-2");
        interruptedRun.setAttemptCount(1);
        interruptedRun.setStartedAt(Instant.now().minusSeconds(10));
        JobExecution savedInterrupted = executionRepository.save(interruptedRun);

        // Also have a normal QUEUED run waiting
        JobExecution normalQueued = new JobExecution(savedJob, Instant.now());
        normalQueued.setStatus(ExecutionStatus.QUEUED);
        executionRepository.save(normalQueued);

        // Trigger startup recovery
        recoveryService.performStartupRecovery();

        // Verify the interrupted run was recovered back to QUEUED
        JobExecution recovered = executionRepository.findById(savedInterrupted.getId()).orElseThrow();
        assertEquals(ExecutionStatus.QUEUED, recovered.getStatus(), "Interrupted execution must be restored to QUEUED");
        assertNull(recovered.getAssignedWorkerId(), "Assigned worker should be cleared on recovery");

        // Verify recovery event log was recorded
        List<TaskEvent> events = eventRepository.findTop100ByOrderByCreatedAtDesc();
        boolean hasRecoveryEvent = events.stream().anyMatch(e -> e.getEventType() == EventType.RECOVERY_PERFORMED);
        assertTrue(hasRecoveryEvent, "A RECOVERY_PERFORMED audit event must be logged");

        // Verify in-memory queue now holds the recovered items
        assertTrue(schedulerService.getQueueSize() >= 2, "In-memory queue should be repopulated with queued executions");
    }
}

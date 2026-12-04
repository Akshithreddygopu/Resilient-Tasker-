package com.resilienttasker.service;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.*;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.JobRepository;
import com.resilienttasker.repository.TaskEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class RetryAndBackoffTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobExecutionRepository executionRepository;

    @Autowired
    private TaskEventRepository eventRepository;

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private RetryPolicy retryPolicy;

    @BeforeEach
    void setup() {
        retryPolicy.setBaseDelaySeconds(1);
        retryPolicy.setMaxDelaySeconds(10);
    }

    @Test
    @DisplayName("Req 1: SUCCESS execution transitions to COMPLETED")
    void testSuccessExecutionBecomesCompleted() {
        Job job = new Job("Test Success", "Desc", Priority.HIGH, TaskType.SUCCESS,
                ScheduleType.IMMEDIATE, null, null, 2, true);
        Job savedJob = jobRepository.save(job);

        JobExecution execution = new JobExecution(savedJob, Instant.now());
        JobExecution savedExec = executionRepository.save(execution);

        // Claim and start
        JobExecution claimed = executionService.claimAndStartExecution(savedExec.getId(), "Worker-1");
        assertNotNull(claimed);
        assertEquals(ExecutionStatus.RUNNING, claimed.getStatus());
        assertEquals(1, claimed.getAttemptCount());

        // Complete execution
        executionService.handleExecutionSuccess(savedExec.getId(), "Worker-1");

        JobExecution completed = executionRepository.findById(savedExec.getId()).orElseThrow();
        assertEquals(ExecutionStatus.COMPLETED, completed.getStatus());
        assertNotNull(completed.getCompletedAt());
    }

    @Test
    @DisplayName("Req 2: FAIL_ONCE is retried and then completes")
    void testFailOnceIsRetriedAndCompletes() {
        Job job = new Job("Test Fail Once", "Desc", Priority.MEDIUM, TaskType.FAIL_ONCE,
                ScheduleType.IMMEDIATE, null, null, 2, true);
        Job savedJob = jobRepository.save(job);

        JobExecution execution = new JobExecution(savedJob, Instant.now());
        JobExecution savedExec = executionRepository.save(execution);

        // Attempt 1: Start and Fail
        executionService.claimAndStartExecution(savedExec.getId(), "Worker-1");
        executionService.handleExecutionFailure(savedExec.getId(), "Worker-1", new RuntimeException("Initial timeout"));

        JobExecution afterAttempt1 = executionRepository.findById(savedExec.getId()).orElseThrow();
        assertEquals(ExecutionStatus.RETRY_WAIT, afterAttempt1.getStatus(), "First failure should enter RETRY_WAIT");
        assertEquals(1, afterAttempt1.getAttemptCount());
        assertNotNull(afterAttempt1.getNextRetryAt());

        // Attempt 2 (Retry 1): Start and Succeed
        executionService.claimAndStartExecution(savedExec.getId(), "Worker-2");
        executionService.handleExecutionSuccess(savedExec.getId(), "Worker-2");

        JobExecution afterAttempt2 = executionRepository.findById(savedExec.getId()).orElseThrow();
        assertEquals(ExecutionStatus.COMPLETED, afterAttempt2.getStatus(), "Should complete on retry");
        assertEquals(2, afterAttempt2.getAttemptCount());
    }

    @Test
    @DisplayName("Req 3: ALWAYS_FAIL with maxRetries=2 performs at most 3 total attempts and becomes FAILED")
    void testAlwaysFailExhaustsRetries() {
        Job job = new Job("Test Always Fail", "Desc", Priority.LOW, TaskType.ALWAYS_FAIL,
                ScheduleType.IMMEDIATE, null, null, 2, true);
        Job savedJob = jobRepository.save(job);

        JobExecution execution = new JobExecution(savedJob, Instant.now());
        JobExecution savedExec = executionRepository.save(execution);

        // Attempt 1 (Initial)
        executionService.claimAndStartExecution(savedExec.getId(), "Worker-1");
        executionService.handleExecutionFailure(savedExec.getId(), "Worker-1", new RuntimeException("Err 1"));
        JobExecution e1 = executionRepository.findById(savedExec.getId()).orElseThrow();
        assertEquals(ExecutionStatus.RETRY_WAIT, e1.getStatus());
        assertEquals(1, e1.getAttemptCount());

        // Attempt 2 (Retry 1)
        executionService.claimAndStartExecution(savedExec.getId(), "Worker-2");
        executionService.handleExecutionFailure(savedExec.getId(), "Worker-2", new RuntimeException("Err 2"));
        JobExecution e2 = executionRepository.findById(savedExec.getId()).orElseThrow();
        assertEquals(ExecutionStatus.RETRY_WAIT, e2.getStatus());
        assertEquals(2, e2.getAttemptCount());

        // Attempt 3 (Retry 2 - Final Attempt)
        executionService.claimAndStartExecution(savedExec.getId(), "Worker-3");
        executionService.handleExecutionFailure(savedExec.getId(), "Worker-3", new RuntimeException("Err 3"));
        JobExecution e3 = executionRepository.findById(savedExec.getId()).orElseThrow();

        // Total 3 attempts reached (1 initial + 2 retries); must be terminal FAILED
        assertEquals(ExecutionStatus.FAILED, e3.getStatus(), "Execution must be FAILED after retries are exhausted");
        assertEquals(3, e3.getAttemptCount(), "Must perform exactly 3 total attempts");
        assertNotNull(e3.getCompletedAt());
        assertTrue(e3.getLastError().contains("Err 3"));
    }

    @Test
    @DisplayName("Exponential backoff delays calculate correctly")
    void testExponentialBackoffCalculation() {
        RetryPolicy policy = new RetryPolicy(2, 30);

        assertEquals(2, policy.calculateDelaySeconds(1)); // 2 * 2^0 = 2
        assertEquals(4, policy.calculateDelaySeconds(2)); // 2 * 2^1 = 4
        assertEquals(8, policy.calculateDelaySeconds(3)); // 2 * 2^2 = 8
        assertEquals(16, policy.calculateDelaySeconds(4)); // 2 * 2^3 = 16
        assertEquals(30, policy.calculateDelaySeconds(5)); // capped at max 30s
    }
}

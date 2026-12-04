package com.resilienttasker.service;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.*;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.JobRepository;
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
class SchedulerLifecycleTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobExecutionRepository executionRepository;

    @Autowired
    private SchedulerService schedulerService;

    @Test
    @DisplayName("Req 5: A future one-time job does not execute early and runs when due")
    void testFutureJobDoesNotExecuteEarly() {
        // Job scheduled 1 hour in future
        Instant futureTime = Instant.now().plusSeconds(3600);
        Job futureJob = new Job("Future Job", "Runs in 1h", Priority.HIGH, TaskType.SUCCESS,
                ScheduleType.ONE_TIME, futureTime, null, 2, true);
        futureJob.setNextRunAt(futureTime);
        jobRepository.save(futureJob);

        // Run scheduler poll
        schedulerService.pollAndQueueDueJobs();

        List<JobExecution> executions = executionRepository.findAll();
        assertTrue(executions.isEmpty(), "Future job must not produce an execution before its scheduled time");

        // Now move the job's nextRunAt into the past (due now)
        futureJob.setNextRunAt(Instant.now().minusSeconds(1));
        jobRepository.save(futureJob);

        schedulerService.pollAndQueueDueJobs();

        List<JobExecution> dueExecutions = executionRepository.findAll();
        assertEquals(1, dueExecutions.size(), "Job must be queued when its due time arrives");
        assertEquals(ExecutionStatus.QUEUED, dueExecutions.get(0).getStatus());
    }

    @Test
    @DisplayName("Req 9: Pausing prevents dispatch; resuming continues queued work")
    void testPauseAndResumeScheduler() {
        Job job = new Job("Pausable Job", "Desc", Priority.MEDIUM, TaskType.SUCCESS,
                ScheduleType.IMMEDIATE, null, null, 2, true);
        Job savedJob = jobRepository.save(job);

        // Pause the scheduler
        schedulerService.pause();
        assertEquals(SchedulerState.PAUSED, schedulerService.getSchedulerState());

        // Trigger scheduler tick while paused
        schedulerService.schedulerTick();

        // When paused, tick exits immediately; no executions created
        List<JobExecution> executionsWhilePaused = executionRepository.findAll();
        assertTrue(executionsWhilePaused.isEmpty(), "Paused scheduler must not create or dispatch work");

        // Resume scheduler
        schedulerService.resume();
        assertEquals(SchedulerState.RUNNING, schedulerService.getSchedulerState());

        // Now tick processes due work
        schedulerService.schedulerTick();
        List<JobExecution> executionsAfterResume = executionRepository.findAll();
        assertEquals(1, executionsAfterResume.size(), "Resumed scheduler must process due work");
    }

    @Test
    @DisplayName("Req 10: Repeated scheduler ticks do not create duplicate JobExecution records")
    void testNoDuplicateExecutionsFromRepeatedTicks() {
        Job job = new Job("Idempotent Job", "Desc", Priority.HIGH, TaskType.SUCCESS,
                ScheduleType.IMMEDIATE, null, null, 2, true);
        Job saved = jobRepository.save(job);

        // Run multiple rapid ticks
        schedulerService.pollAndQueueDueJobs();
        schedulerService.pollAndQueueDueJobs();
        schedulerService.pollAndQueueDueJobs();

        List<JobExecution> executions = executionRepository.findAll();
        assertEquals(1, executions.size(), "Repeated scheduler polling must not produce duplicate JobExecution occurrences");
    }
}

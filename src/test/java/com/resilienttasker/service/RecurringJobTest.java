package com.resilienttasker.service;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.ExecutionStatus;
import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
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
class RecurringJobTest {

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobExecutionRepository executionRepository;

    @Autowired
    private SchedulerService schedulerService;

    @Autowired
    private ExecutionService executionService;

    @Autowired
    private JobService jobService;

    @Test
    @DisplayName("Req 6: Recurring job schedules next run after reaching terminal state and never overlaps itself")
    void testRecurringJobNonOverlapping() {
        // Create a recurring job with 30s interval
        Job job = new Job("Recurring Sync", "Desc", Priority.MEDIUM, TaskType.SUCCESS,
                ScheduleType.RECURRING_INTERVAL, null, 30, 2, true);
        Job savedJob = jobRepository.save(job);

        // 1. First tick polls and queues Run #1
        schedulerService.pollAndQueueDueJobs();
        List<JobExecution> runs = executionRepository.findAll();
        assertEquals(1, runs.size(), "Initial occurrence should be queued");
        JobExecution run1 = runs.get(0);

        // While Run #1 is active (QUEUED or RUNNING), nextRunAt on job is cleared to prevent overlapping ticks
        Job jobWhileRun1Active = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertNull(jobWhileRun1Active.getNextRunAt(), "Active job must not have a duplicate pending nextRunAt");

        // Additional ticks must NOT create run #2
        schedulerService.pollAndQueueDueJobs();
        assertEquals(1, executionRepository.findAll().size(), "Must not overlap runs while previous run is active");

        // 2. Start Run #1 and complete it
        executionService.claimAndStartExecution(run1.getId(), "Worker-1");
        executionService.handleExecutionSuccess(run1.getId(), "Worker-1");

        // 3. Inspect job after terminal state reached
        Job jobAfterRun1 = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertNotNull(jobAfterRun1.getNextRunAt(), "Next occurrence must be scheduled after terminal state");
        assertTrue(jobAfterRun1.getNextRunAt().isAfter(Instant.now().plusSeconds(25)),
                "Next occurrence must be scheduled ~30 seconds in the future");
    }

    @Test
    @DisplayName("Re-enabling a recurring job disabled mid-run restores its nextRunAt")
    void testReEnablingRecurringJobDisabledMidRun() {
        Job job = new Job("Toggleable Recurring", "Desc", Priority.MEDIUM, TaskType.SUCCESS,
                ScheduleType.RECURRING_INTERVAL, null, 20, 2, true);
        Job savedJob = jobRepository.save(job);

        schedulerService.pollAndQueueDueJobs();
        JobExecution run1 = executionRepository.findAll().get(0);

        // Disable while active, then complete the active run
        jobService.toggleJobEnabled(savedJob.getId());
        executionService.claimAndStartExecution(run1.getId(), "Worker-1");
        executionService.handleExecutionSuccess(run1.getId(), "Worker-1");

        Job disabledAfterRun = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertFalse(disabledAfterRun.isEnabled());
        assertNull(disabledAfterRun.getNextRunAt());

        // Re-enable: nextRunAt should be restored automatically
        jobService.toggleJobEnabled(savedJob.getId());
        Job reEnabled = jobRepository.findById(savedJob.getId()).orElseThrow();
        assertTrue(reEnabled.isEnabled());
        assertNotNull(reEnabled.getNextRunAt(), "Re-enabling recurring job must restore nextRunAt");
    }
}

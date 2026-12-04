package com.resilienttasker.task;

import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class BuiltinTaskHandlersTest {

    private Job createDummyJob(TaskType taskType) {
        return new Job("Dummy", "Desc", Priority.MEDIUM, taskType, ScheduleType.IMMEDIATE, null, null, 2, true);
    }

    @Test
    @DisplayName("SUCCESS task handler completes without exceptions")
    void testSuccessHandler() {
        SuccessTaskHandler handler = new SuccessTaskHandler();
        JobExecution execution = new JobExecution(createDummyJob(TaskType.SUCCESS), Instant.now());
        assertDoesNotThrow(() -> handler.execute(execution));
    }

    @Test
    @DisplayName("FAIL_ONCE throws on attempt 1 and succeeds on attempt 2")
    void testFailOnceHandler() {
        FailOnceTaskHandler handler = new FailOnceTaskHandler();
        JobExecution execution = new JobExecution(createDummyJob(TaskType.FAIL_ONCE), Instant.now());

        execution.setAttemptCount(1);
        assertThrows(RuntimeException.class, () -> handler.execute(execution));

        execution.setAttemptCount(2);
        assertDoesNotThrow(() -> handler.execute(execution));
    }

    @Test
    @DisplayName("ALWAYS_FAIL handler always throws an exception")
    void testAlwaysFailHandler() {
        AlwaysFailTaskHandler handler = new AlwaysFailTaskHandler();
        JobExecution execution = new JobExecution(createDummyJob(TaskType.ALWAYS_FAIL), Instant.now());
        execution.setAttemptCount(1);
        assertThrows(RuntimeException.class, () -> handler.execute(execution));
        execution.setAttemptCount(3);
        assertThrows(RuntimeException.class, () -> handler.execute(execution));
    }

    @Test
    @DisplayName("RANDOM_FAILURE behaves deterministically with injected Random")
    void testRandomFailureHandler() {
        RandomFailureTaskHandler handler = new RandomFailureTaskHandler();
        JobExecution execution = new JobExecution(createDummyJob(TaskType.RANDOM_FAILURE), Instant.now());

        // Injected Random with probability test
        handler.setRandom(new Random() {
            @Override
            public double nextDouble() {
                return 0.1; // below 0.50 -> will fail
            }
        });
        assertThrows(RuntimeException.class, () -> handler.execute(execution));

        handler.setRandom(new Random() {
            @Override
            public double nextDouble() {
                return 0.9; // above 0.50 -> will succeed
            }
        });
        assertDoesNotThrow(() -> handler.execute(execution));
    }

    @Test
    @DisplayName("SLOW task executes properly")
    void testSlowHandler() {
        SlowTaskHandler handler = new SlowTaskHandler();
        handler.setDurationMs(100); // short test duration
        JobExecution execution = new JobExecution(createDummyJob(TaskType.SLOW), Instant.now());
        assertDoesNotThrow(() -> handler.execute(execution));
    }
}

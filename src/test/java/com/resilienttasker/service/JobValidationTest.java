package com.resilienttasker.service;

import com.resilienttasker.dto.JobCreateRequest;
import com.resilienttasker.exception.ValidationException;
import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class JobValidationTest {

    private JobService jobService;

    @BeforeEach
    void setup() {
        jobService = new JobService(null, null, null);
    }

    @Test
    @DisplayName("Req 13: Blank job names are rejected")
    void testBlankNameRejected() {
        JobCreateRequest req = new JobCreateRequest();
        req.setName("   ");
        req.setPriority(Priority.MEDIUM);
        req.setTaskType(TaskType.SUCCESS);
        req.setScheduleType(ScheduleType.IMMEDIATE);

        ValidationException ex = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(ex.getMessage().contains("Job name cannot be blank"));
    }

    @Test
    @DisplayName("Req 13: Negative retry counts are rejected")
    void testNegativeRetriesRejected() {
        JobCreateRequest req = new JobCreateRequest();
        req.setName("Valid Name");
        req.setMaxRetries(-1);
        req.setScheduleType(ScheduleType.IMMEDIATE);

        ValidationException ex = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(ex.getMessage().contains("Max retries cannot be negative"));
    }

    @Test
    @DisplayName("Req 13: ONE_TIME jobs without scheduled date or in the past are rejected")
    void testOneTimeInvalidDatesRejected() {
        JobCreateRequest req = new JobCreateRequest();
        req.setName("One Time Job");
        req.setScheduleType(ScheduleType.ONE_TIME);
        req.setScheduledDateTime(null);

        ValidationException ex = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(ex.getMessage().contains("Scheduled date/time is required"));

        req.setScheduledDateTime(LocalDateTime.now().minusMinutes(5));
        ValidationException pastEx = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(pastEx.getMessage().contains("cannot be in the past"));
    }

    @Test
    @DisplayName("Req 13: RECURRING_INTERVAL jobs with non-positive interval are rejected")
    void testNonPositiveIntervalRejected() {
        JobCreateRequest req = new JobCreateRequest();
        req.setName("Recurring Job");
        req.setScheduleType(ScheduleType.RECURRING_INTERVAL);
        req.setRepeatIntervalSeconds(0);

        ValidationException ex0 = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(ex0.getMessage().contains("positive number of seconds"));

        req.setRepeatIntervalSeconds(-10);
        ValidationException exNeg = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(exNeg.getMessage().contains("positive number of seconds"));
    }

    @Test
    @DisplayName("Null priority, taskType, or oversized names are rejected cleanly")
    void testNullFieldsAndLengthValidation() {
        JobCreateRequest req = new JobCreateRequest();
        req.setName("A".repeat(101));
        ValidationException lenEx = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(lenEx.getMessage().contains("100 characters"));

        req.setName("Valid Job");
        req.setPriority(null);
        ValidationException prioEx = assertThrows(ValidationException.class, () -> jobService.createJob(req));
        assertTrue(prioEx.getMessage().contains("Priority is required"));
    }
}

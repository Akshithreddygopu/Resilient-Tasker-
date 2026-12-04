package com.resilienttasker.controller;

import com.resilienttasker.dto.JobCreateRequest;
import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.enums.EventType;
import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
import com.resilienttasker.repository.JobExecutionRepository;
import com.resilienttasker.repository.TaskEventRepository;
import com.resilienttasker.service.JobService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class DashboardViewTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JobService jobService;

    @Autowired
    private JobExecutionRepository executionRepository;

    @Autowired
    private TaskEventRepository eventRepository;

    @Test
    @DisplayName("Dashboard page renders successfully with populated jobs, executions, and events")
    void testDashboardRendersWithPopulatedData() throws Exception {
        JobCreateRequest req = new JobCreateRequest();
        req.setName("Populated Dashboard Job");
        req.setPriority(Priority.HIGH);
        req.setTaskType(TaskType.SUCCESS);
        req.setScheduleType(ScheduleType.IMMEDIATE);
        req.setMaxRetries(0);
        Job job = jobService.createJob(req);

        JobExecution exec = new JobExecution(job, Instant.now());
        executionRepository.save(exec);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Populated Dashboard Job")));
    }

    @Test
    @DisplayName("API handles zero maxRetries, malformed payloads, and worker status logging")
    void testApiValidationAndWorkerEvents() throws Exception {
        // Create job with maxRetries = 0
        String validJson = """
                {
                  "name": "Zero Retry API Job",
                  "priority": "HIGH",
                  "taskType": "SUCCESS",
                  "scheduleType": "IMMEDIATE",
                  "maxRetries": 0,
                  "enabled": true
                }
                """;
        mockMvc.perform(post("/api/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Malformed date/enum payload returns clean 400 JSON
        String badJson = """
                {
                  "name": "Bad Date Job",
                  "priority": "HIGH",
                  "taskType": "SUCCESS",
                  "scheduleType": "ONE_TIME",
                  "scheduledDateTime": "not-a-valid-date"
                }
                """;
        mockMvc.perform(post("/api/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").exists());

        // Invalid worker returns 400 JSON
        mockMvc.perform(post("/api/workers/Worker-99/toggle"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // Valid worker toggle logs WORKER_STATUS_CHANGED
        mockMvc.perform(post("/api/workers/Worker-1/toggle"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("OFFLINE"));

        List<TaskEvent> events = eventRepository.findTop100ByOrderByCreatedAtDesc();
        assertTrue(events.stream().anyMatch(e -> e.getEventType() == EventType.WORKER_STATUS_CHANGED));
    }
}

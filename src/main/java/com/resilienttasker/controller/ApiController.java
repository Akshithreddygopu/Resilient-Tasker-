package com.resilienttasker.controller;

import com.resilienttasker.dto.DashboardSummaryDto;
import com.resilienttasker.dto.JobCreateRequest;
import com.resilienttasker.dto.JobViewDto;
import com.resilienttasker.model.Job;
import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.enums.WorkerState;
import com.resilienttasker.service.JobService;
import com.resilienttasker.service.SchedulerService;
import com.resilienttasker.service.WorkerManager;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final JobService jobService;
    private final SchedulerService schedulerService;
    private final WorkerManager workerManager;

    public ApiController(JobService jobService,
                         SchedulerService schedulerService,
                         WorkerManager workerManager) {
        this.jobService = jobService;
        this.schedulerService = schedulerService;
        this.workerManager = workerManager;
    }

    @GetMapping("/dashboard/summary")
    public ResponseEntity<DashboardSummaryDto> getDashboardSummary() {
        DashboardSummaryDto summary = new DashboardSummaryDto();
        jobService.populateMetrics(summary);
        summary.setSchedulerState(schedulerService.getSchedulerState());
        summary.setWorkers(workerManager.getWorkers());
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/jobs")
    public ResponseEntity<List<JobViewDto>> getJobs() {
        return ResponseEntity.ok(jobService.getAllJobsWithLatestStatus());
    }

    @GetMapping("/executions")
    public ResponseEntity<List<JobExecution>> getExecutions() {
        return ResponseEntity.ok(jobService.getAllExecutions());
    }

    @GetMapping("/events")
    public ResponseEntity<List<TaskEvent>> getEvents() {
        return ResponseEntity.ok(jobService.getRecentEvents());
    }

    @PostMapping("/jobs")
    public ResponseEntity<Map<String, Object>> createJob(@Valid @RequestBody JobCreateRequest request) {
        Job created = jobService.createJob(request);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("jobId", created.getId());
        response.put("message", "Job created successfully");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/jobs/{id}/toggle")
    public ResponseEntity<Map<String, Object>> toggleJob(@PathVariable("id") Long id) {
        jobService.toggleJobEnabled(id);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/jobs/{id}/trigger")
    public ResponseEntity<Map<String, Object>> triggerJob(@PathVariable("id") Long id) {
        schedulerService.triggerJobImmediately(id);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Job triggered successfully");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/jobs/{id}")
    public ResponseEntity<Map<String, Object>> deleteJob(@PathVariable("id") Long id) {
        jobService.deleteJob(id);
        schedulerService.purgeJobFromQueue(id);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/scheduler/pause")
    public ResponseEntity<Map<String, Object>> pauseScheduler() {
        schedulerService.pause();
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("state", schedulerService.getSchedulerState().name());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/scheduler/resume")
    public ResponseEntity<Map<String, Object>> resumeScheduler() {
        schedulerService.resume();
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("state", schedulerService.getSchedulerState().name());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/workers/{id}/toggle")
    public ResponseEntity<Map<String, Object>> toggleWorker(@PathVariable("id") String workerId) {
        WorkerState newState = workerManager.toggleWorkerState(workerId);
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("state", newState.name());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/demo/seed")
    public ResponseEntity<Map<String, Object>> seedDemo() {
        int created = jobService.seedDemoJobs();
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("createdCount", created);
        response.put("message", created > 0
                ? "Seeded " + created + " demo jobs! Watch them execute."
                : "Demo jobs already exist.");
        return ResponseEntity.ok(response);
    }
}

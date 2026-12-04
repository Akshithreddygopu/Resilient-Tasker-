package com.resilienttasker.controller;

import com.resilienttasker.dto.DashboardSummaryDto;
import com.resilienttasker.dto.JobCreateRequest;
import com.resilienttasker.model.enums.Priority;
import com.resilienttasker.model.enums.ScheduleType;
import com.resilienttasker.model.enums.TaskType;
import com.resilienttasker.service.JobService;
import com.resilienttasker.service.SchedulerService;
import com.resilienttasker.service.WorkerManager;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class DashboardViewController {

    private final JobService jobService;
    private final SchedulerService schedulerService;
    private final WorkerManager workerManager;

    public DashboardViewController(JobService jobService,
                                   SchedulerService schedulerService,
                                   WorkerManager workerManager) {
        this.jobService = jobService;
        this.schedulerService = schedulerService;
        this.workerManager = workerManager;
    }

    @GetMapping("/")
    public String showDashboard(Model model) {
        DashboardSummaryDto summary = new DashboardSummaryDto();
        jobService.populateMetrics(summary);
        summary.setSchedulerState(schedulerService.getSchedulerState());
        summary.setWorkers(workerManager.getWorkers());

        model.addAttribute("summary", summary);
        model.addAttribute("jobs", jobService.getAllJobsWithLatestStatus());
        model.addAttribute("executions", jobService.getAllExecutions());
        model.addAttribute("events", jobService.getRecentEvents());
        model.addAttribute("workers", workerManager.getWorkers());
        model.addAttribute("schedulerState", schedulerService.getSchedulerState());
        model.addAttribute("jobForm", new JobCreateRequest());
        model.addAttribute("priorities", Priority.values());
        model.addAttribute("taskTypes", TaskType.values());
        model.addAttribute("scheduleTypes", ScheduleType.values());
        return "dashboard";
    }

    @PostMapping("/jobs/create")
    public String handleJobFormSubmit(@ModelAttribute("jobForm") JobCreateRequest request,
                                      RedirectAttributes redirectAttributes) {
        try {
            jobService.createJob(request);
            redirectAttributes.addFlashAttribute("successMessage", "Job created successfully!");
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/";
    }
}

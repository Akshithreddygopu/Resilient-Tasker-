package com.resilienttasker.dto;

import com.resilienttasker.model.WorkerNode;
import com.resilienttasker.model.enums.SchedulerState;
import java.util.List;

public class DashboardSummaryDto {

    private long totalJobs;
    private long queuedCount;
    private long runningCount;
    private long completedCount;
    private long failedCount;
    private long retriesCount;
    private double averageDurationSeconds;
    private SchedulerState schedulerState;
    private List<WorkerNode> workers;

    public long getTotalJobs() {
        return totalJobs;
    }

    public void setTotalJobs(long totalJobs) {
        this.totalJobs = totalJobs;
    }

    public long getQueuedCount() {
        return queuedCount;
    }

    public void setQueuedCount(long queuedCount) {
        this.queuedCount = queuedCount;
    }

    public long getRunningCount() {
        return runningCount;
    }

    public void setRunningCount(long runningCount) {
        this.runningCount = runningCount;
    }

    public long getCompletedCount() {
        return completedCount;
    }

    public void setCompletedCount(long completedCount) {
        this.completedCount = completedCount;
    }

    public long getFailedCount() {
        return failedCount;
    }

    public void setFailedCount(long failedCount) {
        this.failedCount = failedCount;
    }

    public long getRetriesCount() {
        return retriesCount;
    }

    public void setRetriesCount(long retriesCount) {
        this.retriesCount = retriesCount;
    }

    public double getAverageDurationSeconds() {
        return averageDurationSeconds;
    }

    public void setAverageDurationSeconds(double averageDurationSeconds) {
        this.averageDurationSeconds = averageDurationSeconds;
    }

    public SchedulerState getSchedulerState() {
        return schedulerState;
    }

    public void setSchedulerState(SchedulerState schedulerState) {
        this.schedulerState = schedulerState;
    }

    public List<WorkerNode> getWorkers() {
        return workers;
    }

    public void setWorkers(List<WorkerNode> workers) {
        this.workers = workers;
    }
}

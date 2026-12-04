package com.resilienttasker.model;

import com.resilienttasker.model.enums.WorkerActivity;
import com.resilienttasker.model.enums.WorkerState;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Represents a logical worker node inside the simulated cluster.
 * Tracks operational state (ONLINE / OFFLINE), execution status (IDLE / BUSY),
 * and aggregate run statistics for student inspection.
 */
public class WorkerNode {

    private final String id;
    private volatile WorkerState state;
    private volatile WorkerActivity activity;
    private volatile Long currentExecutionId;
    private final AtomicInteger completedTasksCount = new AtomicInteger(0);
    private final AtomicInteger failedTasksCount = new AtomicInteger(0);

    public WorkerNode(String id) {
        this.id = id;
        this.state = WorkerState.ONLINE;
        this.activity = WorkerActivity.IDLE;
        this.currentExecutionId = null;
    }

    public synchronized boolean isAvailable() {
        return state == WorkerState.ONLINE && activity == WorkerActivity.IDLE;
    }

    public synchronized void assignTask(Long executionId) {
        this.activity = WorkerActivity.BUSY;
        this.currentExecutionId = executionId;
    }

    /**
     * Releases the worker back to IDLE without updating completed/failed counters
     * (used if an execution claim fails before task execution starts).
     */
    public synchronized void cancelAssignment() {
        this.activity = WorkerActivity.IDLE;
        this.currentExecutionId = null;
    }

    public synchronized void releaseTask(boolean success) {
        this.activity = WorkerActivity.IDLE;
        this.currentExecutionId = null;
        if (success) {
            completedTasksCount.incrementAndGet();
        } else {
            failedTasksCount.incrementAndGet();
        }
    }

    public String getId() {
        return id;
    }

    public WorkerState getState() {
        return state;
    }

    public synchronized void setState(WorkerState state) {
        this.state = state;
    }

    public WorkerActivity getActivity() {
        return activity;
    }

    public synchronized void setActivity(WorkerActivity activity) {
        this.activity = activity;
    }

    public Long getCurrentExecutionId() {
        return currentExecutionId;
    }

    public int getCompletedTasksCount() {
        return completedTasksCount.get();
    }

    public int getFailedTasksCount() {
        return failedTasksCount.get();
    }
}

package com.resilienttasker.service;

import com.resilienttasker.exception.ValidationException;
import com.resilienttasker.model.TaskEvent;
import com.resilienttasker.model.WorkerNode;
import com.resilienttasker.model.enums.EventType;
import com.resilienttasker.model.enums.WorkerState;
import com.resilienttasker.repository.TaskEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Manages the 3 simulated logical workers (Worker-1, Worker-2, Worker-3).
 * Handles worker state transitions (ONLINE / OFFLINE) and implements fair
 * round-robin dispatch with retry worker re-routing.
 */
@Service
public class WorkerManager {

    private static final Logger log = LoggerFactory.getLogger(WorkerManager.class);
    private final List<WorkerNode> workers = new ArrayList<>();
    private final AtomicInteger roundRobinCounter = new AtomicInteger(0);
    private final TaskEventRepository eventRepository;

    public WorkerManager() {
        this(null);
    }

    @Autowired
    public WorkerManager(TaskEventRepository eventRepository) {
        this.eventRepository = eventRepository;
        workers.add(new WorkerNode("Worker-1"));
        workers.add(new WorkerNode("Worker-2"));
        workers.add(new WorkerNode("Worker-3"));
    }

    public List<WorkerNode> getWorkers() {
        return Collections.unmodifiableList(workers);
    }

    public WorkerNode getWorker(String id) {
        if (id == null) {
            return null;
        }
        return workers.stream()
                .filter(w -> w.getId().equalsIgnoreCase(id))
                .findFirst()
                .orElse(null);
    }

    public synchronized WorkerState toggleWorkerState(String workerId) {
        WorkerNode worker = getWorker(workerId);
        if (worker == null) {
            throw new ValidationException("Worker not found: " + workerId);
        }
        WorkerState newState = worker.getState() == WorkerState.ONLINE ? WorkerState.OFFLINE : WorkerState.ONLINE;
        setWorkerState(worker.getId(), newState);
        return newState;
    }

    public synchronized void setWorkerState(String workerId, WorkerState state) {
        WorkerNode worker = getWorker(workerId);
        if (worker == null) {
            throw new ValidationException("Worker not found: " + workerId);
        }
        WorkerState previous = worker.getState();
        worker.setState(state);
        log.info("Worker {} state updated from {} to {}", worker.getId(), previous, state);

        if (previous != state && eventRepository != null) {
            eventRepository.save(new TaskEvent(
                    null,
                    null,
                    worker.getId(),
                    EventType.WORKER_STATUS_CHANGED,
                    String.format("Worker %s changed state from %s to %s", worker.getId(), previous, state)
            ));
        }
    }

    public synchronized boolean hasAvailableWorker() {
        return workers.stream().anyMatch(WorkerNode::isAvailable);
    }

    /**
     * Atomically selects an available worker and marks it BUSY for the given execution.
     */
    public synchronized WorkerNode reserveAvailableWorker(String preferredExcludeWorkerId, Long executionId) {
        WorkerNode selected = selectAvailableWorker(preferredExcludeWorkerId);
        if (selected != null) {
            selected.assignTask(executionId);
        }
        return selected;
    }

    /**
     * Selects an ONLINE and IDLE worker.
     * When preferredExcludeWorkerId is provided (e.g. during a retry),
     * it prioritizes an alternative eligible worker if one exists.
     */
    public synchronized WorkerNode selectAvailableWorker(String preferredExcludeWorkerId) {
        List<WorkerNode> available = workers.stream()
                .filter(WorkerNode::isAvailable)
                .toList();

        if (available.isEmpty()) {
            return null;
        }

        // If retry, prefer a different worker if available
        if (preferredExcludeWorkerId != null && available.size() > 1) {
            List<WorkerNode> alternatives = available.stream()
                    .filter(w -> !w.getId().equalsIgnoreCase(preferredExcludeWorkerId))
                    .toList();
            if (!alternatives.isEmpty()) {
                int index = Math.floorMod(roundRobinCounter.getAndIncrement(), alternatives.size());
                return alternatives.get(index);
            }
        }

        // Standard round-robin among all available workers
        int index = Math.floorMod(roundRobinCounter.getAndIncrement(), available.size());
        return available.get(index);
    }
}

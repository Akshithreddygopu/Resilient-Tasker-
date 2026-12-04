package com.resilienttasker.service;

import com.resilienttasker.model.WorkerNode;
import com.resilienttasker.model.enums.WorkerActivity;
import com.resilienttasker.model.enums.WorkerState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkerAssignmentTest {

    private WorkerManager workerManager;

    @BeforeEach
    void setup() {
        workerManager = new WorkerManager();
    }

    @Test
    @DisplayName("Req 7: OFFLINE workers receive no new assignments")
    void testOfflineWorkersReceiveNoAssignments() {
        // Mark Worker-1 and Worker-2 offline
        workerManager.setWorkerState("Worker-1", WorkerState.OFFLINE);
        workerManager.setWorkerState("Worker-2", WorkerState.OFFLINE);

        // Only Worker-3 is ONLINE and IDLE
        WorkerNode assigned1 = workerManager.selectAvailableWorker(null);
        assertNotNull(assigned1);
        assertEquals("Worker-3", assigned1.getId());

        // Mark Worker-3 OFFLINE as well
        workerManager.setWorkerState("Worker-3", WorkerState.OFFLINE);

        // Now all are OFFLINE
        WorkerNode assignedNone = workerManager.selectAvailableWorker(null);
        assertNull(assignedNone, "When all workers are OFFLINE, no assignments must be made");
    }

    @Test
    @DisplayName("Req 8: Retry prefers another eligible worker when one exists")
    void testRetryPrefersDifferentWorker() {
        // All 3 workers are ONLINE and IDLE
        // Previous run failed on Worker-1
        String failedWorker = "Worker-1";

        WorkerNode nextWorker = workerManager.selectAvailableWorker(failedWorker);
        assertNotNull(nextWorker);
        assertNotEquals("Worker-1", nextWorker.getId(), "Retry must prefer an alternate eligible worker");
        assertTrue(nextWorker.getId().equals("Worker-2") || nextWorker.getId().equals("Worker-3"));

        // If Worker-2 and Worker-3 are BUSY, but Worker-1 is available, Worker-1 can still be used as fallback
        WorkerNode w2 = workerManager.getWorker("Worker-2");
        WorkerNode w3 = workerManager.getWorker("Worker-3");
        w2.setActivity(WorkerActivity.BUSY);
        w3.setActivity(WorkerActivity.BUSY);

        WorkerNode fallbackWorker = workerManager.selectAvailableWorker(failedWorker);
        assertNotNull(fallbackWorker);
        assertEquals("Worker-1", fallbackWorker.getId(), "Fallback to previous worker when no other worker is available");
    }
}

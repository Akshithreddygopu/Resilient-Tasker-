package com.resilienttasker.service;

import com.resilienttasker.model.QueuedTaskItem;
import com.resilienttasker.model.enums.Priority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.PriorityBlockingQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PriorityQueueOrderingTest {

    @Test
    @DisplayName("Req 4: HIGH priority runs before MEDIUM and LOW; equal priorities preserve FIFO order")
    void testPriorityAndFifoOrdering() {
        PriorityBlockingQueue<QueuedTaskItem> queue = new PriorityBlockingQueue<>();
        Instant fixedTime = Instant.now();

        // Insert items in mixed order
        QueuedTaskItem low1 = new QueuedTaskItem(1L, 101L, Priority.LOW, fixedTime);
        QueuedTaskItem medium1 = new QueuedTaskItem(2L, 102L, Priority.MEDIUM, fixedTime);
        QueuedTaskItem high1 = new QueuedTaskItem(3L, 103L, Priority.HIGH, fixedTime);
        QueuedTaskItem high2 = new QueuedTaskItem(4L, 104L, Priority.HIGH, fixedTime);
        QueuedTaskItem medium2 = new QueuedTaskItem(5L, 105L, Priority.MEDIUM, fixedTime);
        QueuedTaskItem low2 = new QueuedTaskItem(6L, 106L, Priority.LOW, fixedTime);

        queue.offer(low1);
        queue.offer(medium1);
        queue.offer(high1);
        queue.offer(high2);
        queue.offer(medium2);
        queue.offer(low2);

        List<Long> dequeuedExecutionIds = new ArrayList<>();
        while (!queue.isEmpty()) {
            dequeuedExecutionIds.add(queue.poll().getExecutionId());
        }

        // Expected Order:
        // HIGH first: high1 (3L), then high2 (4L) (FIFO preserved)
        // MEDIUM next: medium1 (2L), then medium2 (5L) (FIFO preserved)
        // LOW last: low1 (1L), then low2 (6L) (FIFO preserved)
        List<Long> expected = List.of(3L, 4L, 2L, 5L, 1L, 6L);
        assertEquals(expected, dequeuedExecutionIds, "Queue should dequeue in strict priority and FIFO order");
    }
}

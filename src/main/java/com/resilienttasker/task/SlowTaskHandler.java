package com.resilienttasker.task;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.TaskType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SlowTaskHandler implements TaskHandler {

    private static final Logger log = LoggerFactory.getLogger(SlowTaskHandler.class);
    private long durationMs = 3500;

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.SLOW;
    }

    @Override
    public void execute(JobExecution execution) throws Exception {
        log.info("Executing SLOW task for run #{}, simulating work for {} ms", execution.getId(), durationMs);
        Thread.sleep(durationMs);
        log.info("SLOW task completed for run #{}", execution.getId());
    }
}

package com.resilienttasker.task;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.TaskType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AlwaysFailTaskHandler implements TaskHandler {

    private static final Logger log = LoggerFactory.getLogger(AlwaysFailTaskHandler.class);

    @Override
    public TaskType getTaskType() {
        return TaskType.ALWAYS_FAIL;
    }

    @Override
    public void execute(JobExecution execution) throws Exception {
        log.warn("Executing ALWAYS_FAIL task for run #{}, attempt #{}", execution.getId(), execution.getAttemptCount());
        Thread.sleep(150);
        throw new RuntimeException("Simulated permanent hardware/downstream failure for demo");
    }
}

package com.resilienttasker.task;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.TaskType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FailOnceTaskHandler implements TaskHandler {

    private static final Logger log = LoggerFactory.getLogger(FailOnceTaskHandler.class);

    @Override
    public TaskType getTaskType() {
        return TaskType.FAIL_ONCE;
    }

    @Override
    public void execute(JobExecution execution) throws Exception {
        log.info("Executing FAIL_ONCE task for run #{}, attempt #{}", execution.getId(), execution.getAttemptCount());
        Thread.sleep(200);
        if (execution.getAttemptCount() <= 1) {
            throw new RuntimeException("Simulated transient connection timeout on attempt 1");
        }
        log.info("FAIL_ONCE task succeeded on attempt #{}", execution.getAttemptCount());
    }
}

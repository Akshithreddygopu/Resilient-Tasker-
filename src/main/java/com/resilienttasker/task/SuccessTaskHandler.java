package com.resilienttasker.task;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.TaskType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SuccessTaskHandler implements TaskHandler {

    private static final Logger log = LoggerFactory.getLogger(SuccessTaskHandler.class);

    @Override
    public TaskType getTaskType() {
        return TaskType.SUCCESS;
    }

    @Override
    public void execute(JobExecution execution) throws Exception {
        log.info("Executing SUCCESS task for run #{}", execution.getId());
        Thread.sleep(300); // brief safe processing simulation
    }
}

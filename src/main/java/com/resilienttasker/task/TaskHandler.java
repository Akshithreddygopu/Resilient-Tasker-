package com.resilienttasker.task;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.TaskType;

/**
 * Strategy interface for safe built-in task execution.
 */
public interface TaskHandler {

    TaskType getTaskType();

    void execute(JobExecution execution) throws Exception;
}

package com.resilienttasker.task;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.TaskType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.util.Random;

@Component
public class RandomFailureTaskHandler implements TaskHandler {

    private static final Logger log = LoggerFactory.getLogger(RandomFailureTaskHandler.class);
    private Random random = new Random();
    private double failureProbability = 0.50; // 50% chance to fail

    public void setRandom(Random random) {
        this.random = random;
    }

    public void setFailureProbability(double failureProbability) {
        this.failureProbability = failureProbability;
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.RANDOM_FAILURE;
    }

    @Override
    public void execute(JobExecution execution) throws Exception {
        log.info("Executing RANDOM_FAILURE task for run #{}, attempt #{}", execution.getId(), execution.getAttemptCount());
        Thread.sleep(200);
        if (random.nextDouble() < failureProbability) {
            throw new RuntimeException("Simulated intermittent network glitch occurred");
        }
        log.info("RANDOM_FAILURE task succeeded on attempt #{}", execution.getAttemptCount());
    }
}

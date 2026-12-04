package com.resilienttasker.model.enums;

public enum TaskType {
    SUCCESS("Finishes cleanly after a short simulation delay"),
    FAIL_ONCE("Fails on attempt 1, then succeeds on retry"),
    ALWAYS_FAIL("Always throws an exception to demonstrate retry limit"),
    RANDOM_FAILURE("Randomly succeeds or fails based on configured probability"),
    SLOW("Simulates a long-running execution (4 seconds) to show worker BUSY state");

    private final String description;

    TaskType(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}

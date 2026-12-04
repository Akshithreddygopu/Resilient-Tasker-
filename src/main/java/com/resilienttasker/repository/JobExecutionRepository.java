package com.resilienttasker.repository;

import com.resilienttasker.model.JobExecution;
import com.resilienttasker.model.enums.ExecutionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface JobExecutionRepository extends JpaRepository<JobExecution, Long> {

    List<JobExecution> findByStatus(ExecutionStatus status);

    List<JobExecution> findByStatusOrderByScheduledForAscIdAsc(ExecutionStatus status);

    List<JobExecution> findByStatusAndNextRetryAtLessThanEqual(ExecutionStatus status, Instant now);

    boolean existsByJobIdAndScheduledFor(Long jobId, Instant scheduledFor);

    List<JobExecution> findByJobIdOrderByCreatedAtDesc(Long jobId);

    List<JobExecution> findAllByOrderByCreatedAtDesc();

    long countByStatus(ExecutionStatus status);

    long countByAttemptCountGreaterThan(int attemptCount);

    boolean existsByJobIdAndStatusIn(Long jobId, List<ExecutionStatus> statuses);

    default boolean hasActiveExecutionForJob(Long jobId) {
        return existsByJobIdAndStatusIn(jobId, List.of(
                ExecutionStatus.QUEUED,
                ExecutionStatus.RUNNING,
                ExecutionStatus.RETRY_WAIT
        ));
    }

    default Double calculateAverageDurationSeconds() {
        List<JobExecution> completed = findByStatus(ExecutionStatus.COMPLETED);
        if (completed.isEmpty()) return 0.0;
        double sum = 0.0;
        int count = 0;
        for (JobExecution e : completed) {
            if (e.getStartedAt() != null && e.getCompletedAt() != null) {
                long ms = Duration.between(e.getStartedAt(), e.getCompletedAt()).toMillis();
                sum += (ms / 1000.0);
                count++;
            }
        }
        return count > 0 ? (sum / count) : 0.0;
    }

    Optional<JobExecution> findTopByJobIdOrderByCreatedAtDesc(Long jobId);
}

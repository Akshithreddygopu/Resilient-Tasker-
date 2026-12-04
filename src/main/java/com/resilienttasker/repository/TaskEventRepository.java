package com.resilienttasker.repository;

import com.resilienttasker.model.TaskEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TaskEventRepository extends JpaRepository<TaskEvent, Long> {

    List<TaskEvent> findTop100ByOrderByCreatedAtDesc();

    List<TaskEvent> findByJobExecutionIdOrderByCreatedAtAsc(Long jobExecutionId);

    void deleteByJobId(Long jobId);
}

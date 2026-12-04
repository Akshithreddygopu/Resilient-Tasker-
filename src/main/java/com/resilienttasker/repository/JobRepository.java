package com.resilienttasker.repository;

import com.resilienttasker.model.Job;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.List;

@Repository
public interface JobRepository extends JpaRepository<Job, Long> {

    List<Job> findByEnabledTrueAndNextRunAtLessThanEqualOrderByPriorityAsc(Instant now);

    List<Job> findAllByOrderByCreatedAtDesc();

    boolean existsByName(String name);
}

# Resilient Tasker - System Architecture

## 1. Overview
Resilient Tasker is a single-JVM, fault-tolerant job scheduling framework built with Java 25 LTS and Spring Boot 3.3.5. It simulates three logical worker nodes (`Worker-1`, `Worker-2`, `Worker-3`) backed by a bounded `ExecutorService` thread pool and uses an H2 persistent file database as the durable source of truth.

> **Architectural Scope Note:** Version 2.0 (Academic Edition) runs locally inside one Java process. Multi-machine cluster consensus, distributed message brokers (Kafka/RabbitMQ/Redis), and remote worker deployment are intentionally out of scope.

---

## 2. Layered Component Architecture

```
Browser UI (Thymeleaf + HTML5 + CSS3 + Vanilla JS)
        │
        ├── GET /                    ──▶ DashboardViewController
        ├── POST /jobs/create        ──▶ DashboardViewController
        └── REST Polling & Actions   ──▶ ApiController (/api/**)
                                                │
                                                ▼
                                    Service & Engine Layer
                  ┌─────────────────────────────┼─────────────────────────────┐
                  ▼                             ▼                             ▼
             JobService                  SchedulerService               WorkerManager
     (CRUD, Validation, Seed)     (1s Tick, PriorityBlockingQueue)   (Worker-1..3, Round-Robin)
                  │                             │                             │
                  │                             ▼                             │
                  │                     ExecutionService ◀────────────────────┘
                  │             (Short @Transactional State Transitions)
                  │                             │
                  └──────────────┬──────────────┘
                                 ▼
                   Spring Data JPA / Hibernate
                                 │
                                 ▼
              H2 File Database (./data/resilienttasker)
                 ├── JOBS
                 ├── JOB_EXECUTIONS (unique: job_id + scheduled_for)
                 └── TASK_EVENTS
```

---

## 3. Data Model Separation
- **`Job` (`jobs`)**: Stores the scheduling definition (`name`, `description`, `priority`, `taskType`, `scheduleType`, `scheduledAt`, `repeatIntervalSeconds`, `nextRunAt`, `maxRetries`, `enabled`).
- **`JobExecution` (`job_executions`)**: Tracks each individual occurrence (`status`, `scheduledFor`, `attemptCount`, `nextRetryAt`, `assignedWorkerId`, `lastError`, `startedAt`, `completedAt`). A unique constraint on `(job_id, scheduled_for)` prevents duplicate occurrences.
- **`TaskEvent` (`task_events`)**: Audit trail recording lifecycle events (`JOB_CREATED`, `JOB_SCHEDULED`, `JOB_QUEUED`, `TASK_ASSIGNED`, `TASK_STARTED`, `TASK_SUCCEEDED`, `TASK_FAILED`, `RETRY_SCHEDULED`, `RETRY_STARTED`, `WORKER_STATUS_CHANGED`, `SCHEDULER_PAUSED`, `SCHEDULER_RESUMED`, `RECOVERY_PERFORMED`).

---

## 4. Concurrency, Retries & Recovery
1. **Priority Queueing**: `PriorityBlockingQueue<QueuedTaskItem>` sorts by `Priority` (`HIGH` > `MEDIUM` > `LOW`), then `scheduledFor`, then an `AtomicLong` FIFO sequence number.
2. **Transaction Discipline**: `SchedulerService` uses `TransactionTemplate` so DB commits finish *before* items enter the in-memory queue. `ExecutionService` opens short transactions only for claiming (`QUEUED` -> `RUNNING`) and recording terminal/retry states; task handlers run outside DB transactions.
3. **Non-Blocking Exponential Backoff**: Failures compute `delay = min(maxDelay, baseDelay * 2^(attempt - 1))`, set `RETRY_WAIT` + `nextRetryAt`, and immediately free the worker thread.
4. **Startup Crash Recovery**: `RecoveryService` listens for `ApplicationReadyEvent`, resets interrupted `RUNNING` executions to `QUEUED`, writes `RECOVERY_PERFORMED` events, and reloads `QUEUED` rows in deterministic order into memory.
5. **Graceful Shutdown**: `ThreadPoolConfig.destroy()` invokes `shutdown()` and `awaitTermination(3, TimeUnit.SECONDS)` before falling back to `shutdownNow()`.

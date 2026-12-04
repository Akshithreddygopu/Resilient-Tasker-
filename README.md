# ResilientTasker: Fault-Tolerant Job Scheduling Framework
**Version 2.0 - Academic Edition**

A robust, fault-tolerant background task scheduling platform built with Java 21, Spring Boot 3, and Spring Data JPA. Designed specifically for academic demonstrations, viva examinations, and project-based learning.

---

## 1. Project Overview & Scope
ResilientTasker manages and executes scheduled background jobs with high reliability. It features:
- **Priority-based Job Queueing**: HIGH priority jobs are dispatched ahead of MEDIUM and LOW; FIFO order is preserved for equal priorities.
- **Multithreaded Worker Simulation**: Simulates three logical worker nodes (`Worker-1`, `Worker-2`, `Worker-3`) backed by a fixed Java `ThreadPoolExecutor`.
- **Automatic Failure Recovery & Exponential Backoff**: Transient errors are automatically retried with non-blocking exponential backoff (`baseDelay * 2^(attempt-1)`).
- **Non-Overlapping Recurring Jobs**: Recurring tasks schedule their next occurrence strictly *after* the previous run reaches a terminal state (`COMPLETED` or `FAILED`).
- **Crash Recovery & Persistence**: Powered by a persistent H2 file database. Interrupted `RUNNING` tasks are automatically recovered back to `QUEUED` upon application restart.
- **Interactive Browser Dashboard**: Real-time monitoring, worker controls, scheduler pause/resume, and live audit event logs.

> [!NOTE]
> **Academic Architecture Disclaimer:**
> This application runs locally inside a single Java process on your computer. Worker-1, Worker-2, and Worker-3 are logical workers simulated inside one Java Virtual Machine. It does **not** deploy a distributed multi-machine physical cluster (e.g. ZooKeeper, Kubernetes, or multi-node Raft). This architectural decision keeps the codebase clear, testable, and beginner-understandable.

---

## 2. Technology Stack
- **Java**: Version 21 (LTS).
- **Framework**: Spring Boot 3.3.5 (Spring MVC, Spring Data JPA, Bean Validation).
- **Database**: H2 Database configured in persistent file mode (`jdbc:h2:file:./data/resilienttasker`).
- **Template Engine**: Thymeleaf + HTML5 + CSS3 + Vanilla JavaScript (zero heavy frontend frameworks).
- **Concurrency Utilities**: `PriorityBlockingQueue`, `ThreadPoolExecutor`, `ScheduledExecutorService`, `AtomicInteger`, `AtomicLong`.
- **Testing**: JUnit 5 (Jupiter), Mockito, AssertJ.
- **Build System**: Apache Maven 3.9+.

---

## 3. Architecture & Data Flow Diagram

```
                               +-----------------------------+
                               |     Browser Interface       |
                               | (Thymeleaf / REST Polling)  |
                               +--------------+--------------+
                                              |
                          HTTP GET / POST     | Actions: Create Job, Pause/Resume,
                                              |          Toggle Worker, Seed Demo
                                              v
                               +-----------------------------+
                               |   Spring MVC Controllers    |
                               | (DashboardViewController,   |
                               |        ApiController)       |
                               +--------------+--------------+
                                              |
                                              v
                               +-----------------------------+
                               |     Job & Scheduler Svc     |
                               +------+---------------+------+
                                      |               |
               1. Save / Update       |               | 2. Periodic Tick (1 sec)
               Job & Executions       v               v
                      +-------------------+   +-----------------------------+
                      |   H2 Persistent   |   |    PriorityBlockingQueue    |
                      |   File Database   |   |   (HIGH > MEDIUM > LOW)     |
                      +-------------------+   +--------------+--------------+
                                                             |
                                                             | 3. Dispatch to available
                                                             |    ONLINE & IDLE worker
                                                             v
                                              +-----------------------------+
                                              |   Simulated Worker Nodes    |
                                              | (Worker-1, Worker-2,        |
                                              |  Worker-3 in 3-thread pool) |
                                              +--------------+--------------+
                                                             |
                                      +----------------------+----------------------+
                                      | 4. Task Handler                             |
                                      v                                             v
                           [Task Succeeded]                                 [Task Failed]
                                  |                                                 |
                       Mark COMPLETED in DB                            Is attempt <= maxRetries?
                                  |                                     /                      \
                    If Recurring: Schedule Next                        /                        \
                    run after interval (+15s)                    [YES: Retry]               [NO: Exhausted]
                                                                      |                            |
                                                          Compute Exp Backoff             Mark FAILED in DB
                                                          Set status: RETRY_WAIT          If Recurring:
                                                          Store nextRetryAt               Schedule Next run
```

---

## 4. Key Java Concurrency Concepts Used
Here is how to explain the core Java concepts in a project viva or interview:

1. **`PriorityBlockingQueue<QueuedTaskItem>`**:
   A thread-safe, unbounded blocking collection where elements are extracted in priority order. We implement `Comparable<QueuedTaskItem>`:
   - Sort by Priority level (`HIGH` = 1, `MEDIUM` = 2, `LOW` = 3).
   - Equal priorities are tie-broken by a deterministic sequence number (`AtomicLong`) to preserve FIFO fairness.
2. **`ThreadPoolExecutor` (Fixed 3-thread pool)**:
   Simulates 3 logical worker threads executing tasks in parallel without spawning unbounded threads. Thread factory names threads (`worker-thread-1` to `3`).
3. **`ScheduledExecutorService` & Non-blocking Retries**:
   The scheduler ticks every second. Notice we **never** call `Thread.sleep()` inside the scheduler or worker threads for retries. Instead, a failed execution is timestamped with `nextRetryAt` in the database. When the scheduler tick sees `nextRetryAt <= now()`, it re-queues the execution.
4. **Short Database Transactions (`@Transactional`)**:
   Transactions are kept minimal: claiming an execution takes a fraction of a millisecond. The long-running task itself executes **outside** any database transaction, preventing table locks or connection pool exhaustion.
5. **Idempotent Claim & Occurrence Safeguards**:
   A database unique constraint `(job_id, scheduled_for)` guarantees that repeated scheduler polling ticks never create duplicate runs. An atomic status check from `QUEUED` to `RUNNING` prevents race conditions.

---

## 5. Built-in Safe Demo Tasks
No arbitrary shell scripts or unsafe code are executed. The system provides 5 safe demonstration handlers:
- **`SUCCESS`**: Simulates quick, normal completion (300ms).
- **`FAIL_ONCE`**: Throws an artificial exception on Attempt 1, then succeeds on Attempt 2 (demonstrating automated retry recovery).
- **`ALWAYS_FAIL`**: Continuously throws an exception until all retries are exhausted (demonstrating `maxRetries` limits and final `FAILED` terminal state).
- **`RANDOM_FAILURE`**: Injects simulated intermittent network glitches based on probability.
- **`SLOW`**: Runs for 3.5 seconds to visibly observe `BUSY` worker status and multi-worker concurrent execution on the dashboard.

---

## 6. Prerequisites and How to Run

### Prerequisites
- Java 21 LTS installed (`java -version`).
- Maven 3.9+ (`mvn -version`).

### Build & Run Commands

```powershell
# Navigate to project directory
cd resilient-tasker

# 1. Run all automated unit and integration tests (13 test scenarios)
mvn clean test

# 2. Package the application jar
mvn package -DskipTests

# 3. Start the application
mvn spring-boot:run
```

Once started:
- **Web Dashboard**: Open [http://localhost:8080](http://localhost:8080) in your browser.
- **H2 Persistent Console**: Open [http://localhost:8080/h2-console](http://localhost:8080/h2-console)
  - JDBC URL: `jdbc:h2:file:./data/resilienttasker`
  - Username: `sa`
  - Password: *(leave blank)*

---

## 7. Interactive Demo Walkthrough
1. **Explore the Dashboard**:
   Open `http://localhost:8080`. Notice the summary cards, the 3 workers (`Worker-1`, `Worker-2`, `Worker-3`), and the audit event stream.
2. **Seed Demo Jobs**:
   Click the **"Seed Demo Jobs"** button at the top. This registers sample jobs (`Fast Success Task`, `Transient Network Flake`, `Persistent Outage Task`, `Recurring Heartbeat Sync`, and `Heavy Compute Task`).
3. **Observe Concurrency & Retries in Real Time**:
   - The dashboard polls every 2 seconds.
   - Watch `Transient Network Flake` fail on attempt 1, transition to `RETRY_WAIT`, wait for its backoff delay, and complete successfully on attempt 2!
   - Watch `Persistent Outage Task` attempt 1, retry 1, retry 2, and then settle into `FAILED` with its error message recorded.
   - Watch `Heavy Compute Task` mark a worker `BUSY` while other workers continue processing other jobs concurrently.
4. **Test Worker Offline Toggle**:
   Click "Toggle Online/Offline" on `Worker-1`. Its badge changes to `OFFLINE`. Notice new tasks are only dispatched to `Worker-2` and `Worker-3`.
5. **Test Scheduler Pause / Resume**:
   Click "Pause Scheduler". The indicator turns amber. No new jobs or retries will be dispatched. Click "Start / Resume" to continue.
6. **Test Restart Crash Recovery**:
   Create a SLOW job or trigger it. While it's running, stop the app (`Ctrl+C`) and restart it (`mvn spring-boot:run`).
   Check the Event Logs: You will see a `RECOVERY_PERFORMED` event, and the interrupted execution will be recovered and re-run to completion!

---

## 8. College Viva & Examination Q&A Guide
- **Q: Why separate `Job` from `JobExecution`?**
  *A:* A `Job` represents the recurring rule or definition (e.g. "Run every 15 seconds"). A `JobExecution` represents an individual historical run (occurrence) with its own attempt count, timestamps, assigned worker, and logs. This is standard enterprise architecture (similar to Spring Batch or Quartz).
- **Q: How do you prevent overlapping runs of recurring tasks?**
  *A:* The scheduler checks `hasActiveExecutionForJob(jobId)`. If a prior run is still `QUEUED`, `RUNNING`, or in `RETRY_WAIT`, the next execution will not be created until the existing run reaches a terminal state (`COMPLETED` or `FAILED`).
- **Q: How does retry routing work?**
  *A:* When `WorkerManager.selectAvailableWorker(preferredExcludeWorkerId)` is invoked for a retry, it excludes the worker that previously experienced the failure if any other worker is currently available. This mitigates node-specific hardware or network errors.

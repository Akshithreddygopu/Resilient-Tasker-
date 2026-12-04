# Resilient Tasker

**Fault-Tolerant Job Scheduling Framework (Version 2.0)**

Resilient Tasker is a Java 25 and Spring Boot 3 background job scheduling framework built for reliable task execution, priority queue management, multithreaded worker simulation, exponential backoff retries, and crash recovery.

> [!NOTE]
> **Architecture Scope Note:** This application runs locally inside a single Java Virtual Machine. `Worker-1`, `Worker-2`, and `Worker-3` are logical worker nodes backed by a fixed `ExecutorService` thread pool rather than separate physical servers or a distributed cluster.

---

## 1. Project Overview
Resilient Tasker schedules, queues, dispatches, and monitors background jobs through a persistent H2 database and a real-time browser dashboard served directly by Spring Boot.

---

## 2. Problem Statement
Background jobs frequently experience transient failures such as temporary network glitches or downstream timeouts. Executing tasks on web request threads or dropping failed runs without retries leads to lost work, thread exhaustion, and poor system reliability.

---

## 3. Project Objectives
- Provide deterministic priority-based job queueing with FIFO fairness for equal priorities.
- Execute multiple jobs concurrently using a bounded Java thread pool.
- Automatically detect failures and schedule non-blocking retries with exponential backoff.
- Prevent overlapping executions for recurring interval jobs.
- Persist job definitions, execution runs, and audit events across application restarts and recover interrupted tasks on startup.

---

## 4. Key Features
- **Flexible Scheduling**: `IMMEDIATE`, `ONE_TIME` (specific date/time), and non-overlapping `RECURRING_INTERVAL` jobs.
- **Priority Queueing**: Thread-safe `PriorityBlockingQueue` dispatching `HIGH` before `MEDIUM` and `LOW`, with sequence-numbered FIFO ordering.
- **3 Simulated Logical Workers**: `Worker-1`, `Worker-2`, and `Worker-3` with `ONLINE`/`OFFLINE` toggles, `IDLE`/`BUSY` tracking, round-robin dispatch, and retry re-routing to alternate workers.
- **Non-Blocking Exponential Backoff**: Configurable `baseDelay * 2^(attempt - 1)` capped by `maxDelay`, scheduled via `nextRetryAt` without blocking threads with `Thread.sleep`.
- **Scheduler Controls**: Live `Start / Resume` and `Pause` controls.
- **Startup Crash Recovery**: Automatically recovers interrupted `RUNNING` executions back to `QUEUED` and reloads queued tasks on startup.
- **Safe Built-in Demo Tasks**: `SUCCESS`, `FAIL_ONCE`, `ALWAYS_FAIL`, `RANDOM_FAILURE`, and `SLOW`, plus one-click demo seeding.
- **Live Browser Dashboard & Audit Log**: Real-time metrics cards, job management table, execution history, worker cards, and event log stream.

---

## 5. Technology Stack
- **Backend**: Java 25 LTS, Spring Boot 3.3.5 (Spring MVC, Spring Data JPA / Hibernate, Bean Validation)
- **Frontend**: Thymeleaf, HTML5, CSS3, Vanilla JavaScript (2-second REST polling)
- **Database**: H2 Database (persistent file mode: `./data/resilienttasker`)
- **Concurrency**: `PriorityBlockingQueue`, `ExecutorService` (`Executors.newFixedThreadPool`), `@Scheduled`, `AtomicInteger`, `AtomicLong`, `TransactionTemplate`
- **Build & Testing**: Apache Maven 3.9+, JUnit 5, Mockito, Spring MockMvc

---

## 6. Project Architecture
See [docs/architecture.md](docs/architecture.md) for the complete architecture specification and data flow.

```
Browser UI (Thymeleaf + Vanilla JS)
   │
   ├── GET / & POST /jobs/create ──▶ DashboardViewController
   └── /api/** REST Endpoints    ──▶ ApiController
                                        │
        ┌───────────────────────────────┼───────────────────────────────┐
        ▼                               ▼                               ▼
   JobService                    SchedulerService                 WorkerManager
(CRUD & Validation)      (1s Tick + PriorityBlockingQueue)    (Worker-1..3 Simulation)
        │                               │                               │
        │                               ▼                               │
        │                       ExecutionService ◀──────────────────────┘
        │               (Short Transactional State Transitions)
        │                               │
        └───────────────┬───────────────┘
                        ▼
           H2 File DB (./data/resilienttasker)
```

---

## 7. Folder Structure

```text
resilient-tasker/
├── docs/
│   ├── architecture.md
│   └── api-documentation.md
├── screenshots/
├── src/
│   ├── main/
│   │   ├── java/com/resilienttasker/
│   │   │   ├── ResilientTaskerApplication.java
│   │   │   ├── config/          # SchedulingConfig, ThreadPoolConfig
│   │   │   ├── controller/      # DashboardViewController, ApiController
│   │   │   ├── dto/             # JobCreateRequest, JobViewDto, DashboardSummaryDto
│   │   │   ├── exception/       # ValidationException, GlobalExceptionHandler
│   │   │   ├── model/           # Job, JobExecution, TaskEvent, WorkerNode, QueuedTaskItem, enums
│   │   │   ├── repository/      # JobRepository, JobExecutionRepository, TaskEventRepository
│   │   │   ├── service/         # JobService, SchedulerService, ExecutionService, RetryPolicy, WorkerManager, RecoveryService
│   │   │   └── task/            # TaskHandler, TaskHandlerRegistry, built-in task handlers
│   │   └── resources/
│   │       ├── application.properties
│   │       ├── static/css/styles.css
│   │       ├── static/js/app.js
│   │       └── templates/       # dashboard.html, error.html
│   └── test/                    # JUnit 5 & Mockito unit/integration tests (26 tests)
├── .editorconfig
├── .env.example
├── .gitignore
├── CONTRIBUTING.md
├── LICENSE
├── pom.xml
└── README.md
```

---

## 8. Installation Instructions

### Prerequisites
- **Java 25 LTS** (`java -version`)
- **Apache Maven 3.9+** (`mvn -version`)

### Setup & Build
```powershell
git clone https://github.com/Akshithreddygopu/Resilient-Tasker-.git
cd Resilient-Tasker-
mvn clean test package
```

---

## 9. Environment Configuration
`src/main/resources/application.properties` supports environment variable overrides with local defaults:

| Variable | Default Value | Description |
| :--- | :--- | :--- |
| `SERVER_PORT` | `8080` | HTTP server port |
| `DB_URL` | `jdbc:h2:file:./data/resilienttasker;DB_CLOSE_DELAY=-1` | Persistent H2 JDBC URL |
| `DB_USERNAME` | `sa` | H2 database username |
| `DB_PASSWORD` | *(empty)* | H2 database password |
| `H2_CONSOLE_ENABLED` | `true` | Enable `/h2-console` |
| `JPA_SHOW_SQL` | `false` | Log Hibernate SQL statements |
| `LOG_LEVEL` | `INFO` | Logging level for `com.resilienttasker` |
| `SCHEDULER_TICK_INTERVAL_MS` | `1000` | Scheduler polling tick interval (ms) |
| `RETRY_BASE_DELAY_SECONDS` | `2` | Initial exponential backoff delay (s) |
| `RETRY_MAX_DELAY_SECONDS` | `30` | Maximum exponential backoff delay (s) |
| `WORKER_THREAD_COUNT` | `3` | Number of worker threads in pool |

Copy `.env.example` to `.env` when overriding settings locally. Never commit `.env` with sensitive credentials.

---

## 10. Running the Application (Frontend & Backend)
The Thymeleaf UI and REST backend are served together by Spring Boot:

```powershell
# Run in development mode with Maven
mvn spring-boot:run

# Or run the packaged executable JAR
java -jar target/resilient-tasker-2.0.0.jar
```

- **Web Dashboard**: [http://localhost:8080](http://localhost:8080)
- **Authentication**: Not implemented in Version 2.0 (single-user local academic setup).

---

## 11. Database Setup
H2 runs automatically in embedded persistent file mode (`./data/resilienttasker`). Hibernate creates and updates the `jobs`, `job_executions`, and `task_events` tables on startup (`spring.jpa.hibernate.ddl-auto=update`).

To inspect tables via the H2 Console:
- URL: [http://localhost:8080/h2-console](http://localhost:8080/h2-console)
- JDBC URL: `jdbc:h2:file:./data/resilienttasker`
- Username: `sa` | Password: *(blank)*

---

## 12. API Documentation
Full endpoint specifications and example payloads are documented in [docs/api-documentation.md](docs/api-documentation.md):
- `GET /api/dashboard/summary`
- `GET /api/jobs`, `POST /api/jobs`, `POST /api/jobs/{id}/trigger`, `POST /api/jobs/{id}/toggle`, `DELETE /api/jobs/{id}`
- `GET /api/executions`, `GET /api/events`
- `POST /api/scheduler/pause`, `POST /api/scheduler/resume`
- `POST /api/workers/{id}/toggle`
- `POST /api/demo/seed`

---

## 13. Screenshots
Place captured dashboard screenshots in the `screenshots/` directory:
- `screenshots/dashboard-overview.png` *(placeholder — capture running UI at `http://localhost:8080`)*
- `screenshots/worker-concurrency-and-retries.png` *(placeholder)*

---

## 14. Future Enhancements
- Master-node election and multi-node cluster coordination.
- Distributed state replication across external databases (PostgreSQL) or brokers (Kafka/RabbitMQ/Redis).
- Real network heartbeats and remote worker agents.
- CPU/RAM-aware resource scheduling, distributed tracing, and PDF/HTML exportable reports.
- Role-based authentication and multi-tenant access control.

---

## 15. Contribution Guidelines
See [CONTRIBUTING.md](CONTRIBUTING.md) for branching, coding standards, and test requirements.

---

## 16. License
Licensed under the [MIT License](LICENSE).

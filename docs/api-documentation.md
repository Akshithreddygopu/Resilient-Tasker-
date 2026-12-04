# Resilient Tasker - API Documentation

All REST API endpoints are served by `ApiController` under `/api` and return JSON responses. Validation and malformed payload errors are handled by `GlobalExceptionHandler` and return HTTP `400 Bad Request` with `{"success": false, "error": "..."}`.

> **Authentication Note:** Authentication and authorization are not implemented in Version 2.0 (designed as a local single-user academic application).

---

## 1. Dashboard & Monitoring

### `GET /api/dashboard/summary`
Returns live application metrics, scheduler state, and simulated worker statuses.

**Response (`200 OK`):**
```json
{
  "totalJobs": 5,
  "queuedCount": 0,
  "runningCount": 0,
  "completedCount": 12,
  "failedCount": 1,
  "retriesCount": 2,
  "averageDurationSeconds": 0.4,
  "schedulerState": "RUNNING",
  "workers": [
    {
      "id": "Worker-1",
      "state": "ONLINE",
      "activity": "IDLE",
      "currentExecutionId": null,
      "completedTasksCount": 4,
      "failedTasksCount": 1,
      "available": true
    }
  ]
}
```

### `GET /api/jobs`
Lists all registered jobs ordered by `createdAt DESC`, including each job's `latestStatus`.

### `GET /api/executions`
Lists all `JobExecution` records ordered by `createdAt DESC`.

### `GET /api/events`
Returns the most recent 100 `TaskEvent` audit entries ordered by `createdAt DESC`.

---

## 2. Job Management

### `POST /api/jobs`
Creates and validates a new job definition.

**Request Body:**
```json
{
  "name": "Sync Customer Records",
  "description": "High priority sync task",
  "priority": "HIGH",
  "taskType": "SUCCESS",
  "scheduleType": "IMMEDIATE",
  "scheduledDateTime": null,
  "repeatIntervalSeconds": null,
  "maxRetries": 2,
  "enabled": true
}
```
- `priority`: `HIGH`, `MEDIUM`, `LOW`
- `taskType`: `SUCCESS`, `FAIL_ONCE`, `ALWAYS_FAIL`, `RANDOM_FAILURE`, `SLOW`
- `scheduleType`: `IMMEDIATE`, `ONE_TIME` (requires future/current `scheduledDateTime`), `RECURRING_INTERVAL` (requires positive `repeatIntervalSeconds`)

**Response (`200 OK`):**
```json
{
  "success": true,
  "jobId": 1,
  "message": "Job created successfully"
}
```

### `POST /api/jobs/{id}/trigger`
Queues an immediate manual execution of the specified job.

### `POST /api/jobs/{id}/toggle`
Toggles a job between enabled and disabled. Re-enabling an idle recurring job automatically restores `nextRunAt`.

### `DELETE /api/jobs/{id}`
Deletes a job, its execution history, and associated events (rejected with `400` if an execution is currently `RUNNING`).

---

## 3. Scheduler & Worker Controls

### `POST /api/scheduler/pause`
Pauses the scheduler (`PAUSED`) and logs a `SCHEDULER_PAUSED` event.

### `POST /api/scheduler/resume`
Resumes the scheduler (`RUNNING`) and logs a `SCHEDULER_RESUMED` event.

### `POST /api/workers/{id}/toggle`
Toggles a worker (`Worker-1`, `Worker-2`, `Worker-3`) between `ONLINE` and `OFFLINE`, logging `WORKER_STATUS_CHANGED`.

### `POST /api/demo/seed`
Seeds up to 5 built-in demo jobs without duplicating existing demo jobs.

---

## 4. MVC Web Routes
- `GET /` — Renders the Thymeleaf dashboard (`templates/dashboard.html`).
- `POST /jobs/create` — Handles standard HTML form submission with flash feedback and redirects to `/`.
- `/h2-console` — H2 embedded database web console (when `H2_CONSOLE_ENABLED=true`).

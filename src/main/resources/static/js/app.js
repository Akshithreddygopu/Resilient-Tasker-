document.addEventListener('DOMContentLoaded', () => {
    initScheduleTypeVisibility();
    initFormSubmission();
    refreshDashboard();
    startPolling();
});

let toastTimer = null;

function showToast(message, isError = false) {
    const toast = document.getElementById('toast');
    if (!toast) return;
    toast.textContent = message;
    toast.style.borderColor = isError ? '#f43f5e' : '#10b981';
    toast.style.opacity = '1';
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
        toast.style.opacity = '0';
    }, 3200);
}

function initScheduleTypeVisibility() {
    const scheduleSelect = document.getElementById('scheduleType');
    const oneTimeGroup = document.getElementById('oneTimeGroup');
    const recurringGroup = document.getElementById('recurringGroup');

    function update() {
        const val = scheduleSelect.value;
        if (oneTimeGroup) oneTimeGroup.style.display = (val === 'ONE_TIME') ? 'flex' : 'none';
        if (recurringGroup) recurringGroup.style.display = (val === 'RECURRING_INTERVAL') ? 'flex' : 'none';
    }

    if (scheduleSelect) {
        scheduleSelect.addEventListener('change', update);
        update();
    }
}

function initFormSubmission() {
    const form = document.getElementById('createJobForm');
    if (!form) return;

    form.addEventListener('submit', async (e) => {
        e.preventDefault();

        const repeatRaw = document.getElementById('repeatInterval').value;
        const maxRetriesRaw = document.getElementById('maxRetries').value;
        const parsedMaxRetries = maxRetriesRaw === '' ? 2 : Number(maxRetriesRaw);

        const payload = {
            name: document.getElementById('jobName').value,
            description: document.getElementById('jobDescription').value,
            priority: document.getElementById('jobPriority').value,
            taskType: document.getElementById('taskType').value,
            scheduleType: document.getElementById('scheduleType').value,
            repeatIntervalSeconds: repeatRaw !== '' ? Number(repeatRaw) : null,
            maxRetries: Number.isNaN(parsedMaxRetries) ? 2 : parsedMaxRetries,
            enabled: document.getElementById('jobEnabled').checked
        };

        const dateTimeVal = document.getElementById('scheduledDateTime').value;
        if (dateTimeVal && payload.scheduleType === 'ONE_TIME') {
            payload.scheduledDateTime = dateTimeVal;
        }

        try {
            const res = await fetch('/api/jobs', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            const data = await res.json();
            if (res.ok && data.success) {
                showToast("Job created successfully!");
                form.reset();
                initScheduleTypeVisibility();
                refreshDashboard();
            } else {
                showToast(data.error || "Failed to create job", true);
            }
        } catch (err) {
            showToast("Network error creating job", true);
        }
    });
}

async function apiAction(url, method, successMessage) {
    try {
        const res = await fetch(url, { method });
        const data = await res.json().catch(() => ({}));
        if (res.ok && data.success !== false) {
            showToast(data.message || successMessage);
            refreshDashboard();
        } else {
            showToast(data.error || "Request failed", true);
        }
    } catch (err) {
        showToast("Network error communicating with server", true);
    }
}

function pauseScheduler() {
    apiAction('/api/scheduler/pause', 'POST', 'Scheduler paused');
}

function resumeScheduler() {
    apiAction('/api/scheduler/resume', 'POST', 'Scheduler resumed');
}

function toggleWorker(workerId) {
    apiAction(`/api/workers/${encodeURIComponent(workerId)}/toggle`, 'POST', `Worker ${workerId} status toggled`);
}

function toggleJob(jobId) {
    apiAction(`/api/jobs/${jobId}/toggle`, 'POST', `Job #${jobId} state toggled`);
}

function triggerJob(jobId) {
    apiAction(`/api/jobs/${jobId}/trigger`, 'POST', `Job #${jobId} manually triggered!`);
}

function deleteJob(jobId) {
    if (!confirm(`Delete Job #${jobId} and all history?`)) return;
    apiAction(`/api/jobs/${jobId}`, 'DELETE', `Job #${jobId} deleted`);
}

function seedDemoJobs() {
    apiAction('/api/demo/seed', 'POST', 'Demo jobs seeded');
}

async function refreshDashboard() {
    try {
        const [summaryRes, jobsRes, execRes, eventsRes] = await Promise.all([
            fetch('/api/dashboard/summary'),
            fetch('/api/jobs'),
            fetch('/api/executions'),
            fetch('/api/events')
        ]);

        if (summaryRes.ok) {
            const summary = await summaryRes.json();
            updateSummaryUI(summary);
        }
        if (jobsRes.ok) {
            const jobs = await jobsRes.json();
            updateJobsTable(jobs);
        }
        if (execRes.ok) {
            const executions = await execRes.json();
            updateExecutionsTable(executions);
        }
        if (eventsRes.ok) {
            const events = await eventsRes.json();
            updateEventsLog(events);
        }
    } catch (err) {
        console.warn("Poll refresh skipped:", err);
    }
}

function updateSummaryUI(summary) {
    document.getElementById('metricTotalJobs').textContent = summary.totalJobs;
    document.getElementById('metricQueued').textContent = summary.queuedCount;
    document.getElementById('metricRunning').textContent = summary.runningCount;
    document.getElementById('metricCompleted').textContent = summary.completedCount;
    document.getElementById('metricFailed').textContent = summary.failedCount;
    document.getElementById('metricRetries').textContent = summary.retriesCount;
    document.getElementById('metricAvgDuration').textContent = summary.averageDurationSeconds + 's';

    const stateBadge = document.getElementById('schedulerStateBadge');
    const pulseDot = document.getElementById('pulseDot');
    if (stateBadge && pulseDot) {
        stateBadge.textContent = summary.schedulerState;
        if (summary.schedulerState === 'RUNNING') {
            stateBadge.className = 'badge badge-online';
            pulseDot.className = 'pulse-dot';
        } else {
            stateBadge.className = 'badge badge-offline';
            pulseDot.className = 'pulse-dot paused';
        }
    }

    if (summary.workers && summary.workers.length > 0) {
        summary.workers.forEach(w => {
            const card = document.getElementById(`worker-card-${w.id}`);
            if (card) {
                const workerStateBadge = card.querySelector('.state-badge');
                const activityBadge = card.querySelector('.activity-badge');
                const currentJobEl = card.querySelector('.worker-current-job');
                const completedCountEl = card.querySelector('.stat-completed');
                const failedCountEl = card.querySelector('.stat-failed');

                if (workerStateBadge) {
                    workerStateBadge.textContent = w.state;
                    workerStateBadge.className = `badge state-badge badge-${w.state.toLowerCase()}`;
                }
                if (activityBadge) {
                    activityBadge.textContent = w.activity;
                    activityBadge.className = `badge activity-badge badge-${w.activity.toLowerCase()}`;
                }
                if (currentJobEl) {
                    currentJobEl.innerHTML = w.currentExecutionId
                        ? `<span>Processing Run: <strong>#${w.currentExecutionId}</strong></span>`
                        : `<span>Idle - Waiting for work</span>`;
                }
                if (completedCountEl) completedCountEl.textContent = w.completedTasksCount;
                if (failedCountEl) failedCountEl.textContent = w.failedTasksCount;
            }
        });
    }
}

function updateJobsTable(jobs) {
    const tbody = document.getElementById('jobsTableBody');
    if (!tbody) return;
    if (jobs.length === 0) {
        tbody.innerHTML = '<tr><td colspan="9" style="text-align:center; color:#64748b;">No jobs registered yet. Click "Seed Demo Jobs" above!</td></tr>';
        return;
    }

    tbody.innerHTML = jobs.map(j => {
        const nextRun = j.nextRunAt ? new Date(j.nextRunAt).toLocaleTimeString() : 'N/A';
        const pClass = `priority-${j.priority.toLowerCase()}`;
        const latest = j.latestStatus || 'NONE';
        const latestClass = latest !== 'NONE' ? `badge badge-${latest.toLowerCase()}` : 'badge badge-offline';
        return `
            <tr>
                <td>#${j.id}</td>
                <td><strong>${escapeHtml(j.name)}</strong></td>
                <td><span class="${pClass}">${j.priority}</span></td>
                <td>${j.taskType}</td>
                <td>${j.scheduleType}</td>
                <td>${nextRun}</td>
                <td><span class="${latestClass}">${latest}</span></td>
                <td>
                    <span class="badge ${j.enabled ? 'badge-online' : 'badge-offline'}">${j.enabled ? 'ENABLED' : 'DISABLED'}</span>
                </td>
                <td>
                    <div style="display:flex; gap:6px;">
                        <button class="btn btn-outline btn-sm" onclick="triggerJob(${j.id})" title="Trigger Run Now">&#9654; Run</button>
                        <button class="btn btn-outline btn-sm" onclick="toggleJob(${j.id})">${j.enabled ? 'Disable' : 'Enable'}</button>
                        <button class="btn btn-outline btn-sm" onclick="deleteJob(${j.id})" style="color:#f43f5e;">&times;</button>
                    </div>
                </td>
            </tr>
        `;
    }).join('');
}

function updateExecutionsTable(executions) {
    const tbody = document.getElementById('executionsTableBody');
    if (!tbody) return;
    if (executions.length === 0) {
        tbody.innerHTML = '<tr><td colspan="7" style="text-align:center; color:#64748b;">No executions logged yet.</td></tr>';
        return;
    }

    tbody.innerHTML = executions.slice(0, 50).map(e => {
        const statusBadge = `<span class="badge badge-${e.status.toLowerCase()}">${e.status}</span>`;
        const worker = e.assignedWorkerId ? e.assignedWorkerId : '-';
        const start = e.startedAt ? new Date(e.startedAt).toLocaleTimeString() : '-';
        const end = e.completedAt ? new Date(e.completedAt).toLocaleTimeString() : '-';
        const shortErr = e.lastError && e.lastError.length > 35
            ? e.lastError.substring(0, 35) + '...'
            : e.lastError;
        const error = e.lastError
            ? `<span style="color:#fb7185;" title="${escapeHtml(e.lastError)}">${escapeHtml(shortErr)}</span>`
            : '-';

        return `
            <tr>
                <td>#${e.id}</td>
                <td>${escapeHtml(e.job.name)}</td>
                <td>${statusBadge}</td>
                <td>Attempt ${e.attemptCount} / ${e.job.maxRetries + 1}</td>
                <td>${worker}</td>
                <td>${start} - ${end}</td>
                <td>${error}</td>
            </tr>
        `;
    }).join('');
}

function updateEventsLog(events) {
    const container = document.getElementById('eventLogStream');
    if (!container) return;
    if (events.length === 0) {
        container.innerHTML = '<div style="color:#64748b; padding:10px;">No events recorded.</div>';
        return;
    }

    container.innerHTML = events.slice(0, 60).map(ev => {
        const time = new Date(ev.createdAt).toLocaleTimeString();
        let color = '#38bdf8';
        if (ev.eventType.includes('FAIL')) color = '#f43f5e';
        else if (ev.eventType.includes('SUCCEED')) color = '#34d399';
        else if (ev.eventType.includes('RETRY')) color = '#c084fc';
        else if (ev.eventType.includes('RECOVERY')) color = '#fbbf24';

        return `
            <div class="log-entry">
                <span class="log-time">[${time}]</span>
                <span class="log-type" style="color:${color};">[${ev.eventType}]</span>
                <span class="log-msg">${escapeHtml(ev.message)}</span>
            </div>
        `;
    }).join('');
}

function escapeHtml(text) {
    if (!text) return '';
    return String(text)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#039;");
}

function startPolling() {
    setInterval(refreshDashboard, 2000);
}

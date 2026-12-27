/* ============================================================================
   CTF – Admin Dashboard Controller (10-Question Edition for Friend)
   ============================================================================ */

(() => {
    "use strict";

    const QUESTION_FIELDS = [
        { key: "favouritePerson", label: "❤️ Who is your favourite person in this world?" },
        { key: "secretTalent", label: "🤫 What is one secret talent you have?" },
        { key: "irritatingPerson", label: "😂 Who is the person irritating you the most right now?" },
        { key: "biggestDream", label: "🌟 What is your biggest dream?" },
        { key: "invisibleDay", label: "😎 If you could become invisible for one day, what would you do?" },
        { key: "dumbestLie", label: "🤡 What is the dumbest lie you have ever told?" },
        { key: "firstMessageBored", label: "💬 Who is the first person you message when you are bored?" },
        { key: "biggestExcuse", label: "💤 What is your biggest excuse for not doing work?" },
        { key: "neverTellParents", label: "🔥 What is one thing you would never tell your parents?" },
        { key: "knowsAllSecrets", label: "🤣 Who knows all your secrets?" }
    ];

    const loginSection = document.getElementById("admin-login-section");
    const dashboardSection = document.getElementById("admin-dashboard-section");
    const logoutBtn = document.getElementById("logout-btn");

    const configWarning = document.getElementById("config-warning");
    const loginError = document.getElementById("login-error");
    const loginForm = document.getElementById("login-form");
    const usernameInput = document.getElementById("admin-username");
    const passwordInput = document.getElementById("admin-password");
    const togglePwBtn = document.getElementById("toggle-pw-btn");
    const loginBtn = document.getElementById("login-btn");

    const adminUserLabel = document.getElementById("admin-user-label");
    const statTotal = document.getElementById("stat-total");
    const statFiltered = document.getElementById("stat-filtered");
    const statLatest = document.getElementById("stat-latest");
    const searchInput = document.getElementById("search-input");
    const clearSearchBtn = document.getElementById("clear-search-btn");
    const refreshBtn = document.getElementById("refresh-btn");
    const dashboardError = document.getElementById("dashboard-error");
    const tbody = document.getElementById("submissions-tbody");
    const tableEl = document.getElementById("submissions-table");
    const emptyState = document.getElementById("empty-state");
    const emptyStateText = document.getElementById("empty-state-text");

    const detailModal = document.getElementById("detail-modal");
    const modalIdBadge = document.getElementById("modal-id-badge");
    const modalTitle = document.getElementById("modal-title");
    const modalTimestamp = document.getElementById("modal-timestamp");
    const modalAnswers = document.getElementById("modal-answers");
    const modalCloseBtn = document.getElementById("modal-close-btn");
    const modalDoneBtn = document.getElementById("modal-done-btn");
    const copySubmissionBtn = document.getElementById("copy-submission-btn");

    let activeModalSubmission = null;
    let searchTimer = null;

    function formatDate(isoString) {
        if (!isoString) return "—";
        const d = new Date(isoString);
        if (Number.isNaN(d.getTime())) return isoString;
        return d.toLocaleString(undefined, {
            year: "numeric",
            month: "short",
            day: "numeric",
            hour: "2-digit",
            minute: "2-digit",
            second: "2-digit"
        });
    }

    function showLogin(warningMessage) {
        dashboardSection.classList.add("hidden");
        logoutBtn.classList.add("hidden");
        loginSection.classList.remove("hidden");

        if (warningMessage) {
            configWarning.textContent = warningMessage;
            configWarning.classList.remove("hidden");
        } else {
            configWarning.classList.add("hidden");
        }
    }

    function showDashboard(username) {
        loginSection.classList.add("hidden");
        dashboardSection.classList.remove("hidden");
        logoutBtn.classList.remove("hidden");
        adminUserLabel.textContent = username || "admin";
    }

    async function checkSession() {
        try {
            const resp = await fetch("api/admin/session", {
                headers: { "Accept": "application/json" }
            });
            const data = await resp.json().catch(() => ({}));

            if (resp.status === 503 || data.configured === false) {
                showLogin(data.error || "Admin environment variables are not configured on the server.");
                return;
            }

            if (data.authenticated) {
                showDashboard(data.username);
                await loadSubmissions();
            } else {
                showLogin();
            }
        } catch (err) {
            showLogin(`Unable to reach backend API: ${err.message}`);
        }
    }

    async function loadSubmissions() {
        dashboardError.classList.add("hidden");
        dashboardError.textContent = "";

        const query = searchInput.value.trim();
        const url = query
            ? `api/admin/submissions?q=${encodeURIComponent(query)}`
            : "api/admin/submissions";

        try {
            refreshBtn.disabled = true;
            const resp = await fetch(url, {
                headers: { "Accept": "application/json" }
            });

            if (resp.status === 401) {
                showLogin("Your session expired. Please sign in again.");
                return;
            }

            const data = await resp.json().catch(() => ({}));
            if (!resp.ok) {
                throw new Error(data.error || `Server returned HTTP ${resp.status}`);
            }

            adminUserLabel.textContent = data.adminUser || adminUserLabel.textContent;
            statTotal.textContent = String(data.totalCount ?? 0);
            statFiltered.textContent = String(data.filteredCount ?? 0);

            const rows = Array.isArray(data.submissions) ? data.submissions : [];
            statLatest.textContent = rows.length > 0 ? formatDate(rows[0].submittedAt) : "—";

            renderTable(rows, query);
        } catch (err) {
            dashboardError.textContent = `Error loading submissions: ${err.message}`;
            dashboardError.classList.remove("hidden");
        } finally {
            refreshBtn.disabled = false;
        }
    }

    function makeTextCell(text, extraClass) {
        const td = document.createElement("td");
        const span = document.createElement("div");
        span.className = extraClass ? `cell-clamp ${extraClass}` : "cell-clamp";
        span.textContent = text == null ? "" : String(text);
        span.title = text == null ? "" : String(text);
        td.appendChild(span);
        return td;
    }

    function renderTable(rows, query) {
        tbody.innerHTML = "";

        if (rows.length === 0) {
            tableEl.classList.add("hidden");
            emptyState.classList.remove("hidden");
            emptyStateText.textContent = query
                ? `No participants matched "${query}".`
                : "No quiz submissions yet. Share the quiz link to prank your friends!";
            return;
        }

        tableEl.classList.remove("hidden");
        emptyState.classList.add("hidden");

        rows.forEach((row) => {
            const tr = document.createElement("tr");

            const idTd = document.createElement("td");
            idTd.className = "cell-id";
            idTd.textContent = `#${row.id}`;
            tr.appendChild(idTd);

            tr.appendChild(makeTextCell(row.participantName, "cell-name"));
            QUESTION_FIELDS.forEach((q) => {
                tr.appendChild(makeTextCell(row[q.key], ""));
            });

            const timeTd = document.createElement("td");
            timeTd.className = "cell-time";
            timeTd.textContent = formatDate(row.submittedAt);
            tr.appendChild(timeTd);

            const actionTd = document.createElement("td");
            const viewBtn = document.createElement("button");
            viewBtn.type = "button";
            viewBtn.className = "btn-view";
            viewBtn.textContent = "View";
            viewBtn.addEventListener("click", () => openDetailModal(row.id, row));
            actionTd.appendChild(viewBtn);
            tr.appendChild(actionTd);

            tbody.appendChild(tr);
        });
    }

    async function openDetailModal(id, fallbackRow) {
        let row = fallbackRow;
        try {
            const resp = await fetch(`api/admin/submissions/${encodeURIComponent(id)}`, {
                headers: { "Accept": "application/json" }
            });
            if (resp.status === 401) {
                showLogin("Session expired. Please sign in again.");
                return;
            }
            if (resp.ok) {
                row = await resp.json();
            }
        } catch (_) {
            // fallback to row already loaded
        }

        activeModalSubmission = row;
        modalIdBadge.textContent = `Submission #${row.id}`;
        modalTitle.textContent = row.participantName;
        modalTimestamp.textContent = `Submitted: ${formatDate(row.submittedAt)}`;
        copySubmissionBtn.textContent = "Copy Summary";

        modalAnswers.innerHTML = "";
        QUESTION_FIELDS.forEach((q, idx) => {
            const item = document.createElement("div");
            item.className = "summary-item";

            const qEl = document.createElement("div");
            qEl.className = "summary-q";
            qEl.textContent = `${idx + 1}. ${q.label}`;

            const aEl = document.createElement("div");
            aEl.className = "summary-a";
            aEl.textContent = row[q.key] == null ? "" : String(row[q.key]);

            item.appendChild(qEl);
            item.appendChild(aEl);
            modalAnswers.appendChild(item);
        });

        detailModal.classList.remove("hidden");
    }

    function closeModal() {
        detailModal.classList.add("hidden");
        activeModalSubmission = null;
    }

    togglePwBtn.addEventListener("click", () => {
        const isPw = passwordInput.type === "password";
        passwordInput.type = isPw ? "text" : "password";
        togglePwBtn.textContent = isPw ? "Hide" : "Show";
    });

    loginForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        loginError.classList.add("hidden");
        loginError.textContent = "";

        const username = usernameInput.value.trim();
        const password = passwordInput.value;

        if (!username || !password) {
            loginError.textContent = "Please enter both username and password.";
            loginError.classList.remove("hidden");
            return;
        }

        loginBtn.disabled = true;
        loginBtn.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>Verifying...</span>`;

        try {
            const resp = await fetch("api/admin/login", {
                method: "POST",
                headers: {
                    "Content-Type": "application/json; charset=UTF-8",
                    "Accept": "application/json"
                },
                body: JSON.stringify({ username, password })
            });

            const data = await resp.json().catch(() => ({}));
            if (!resp.ok) {
                throw new Error(data.error || `Login failed (HTTP ${resp.status}).`);
            }

            passwordInput.value = "";
            showDashboard(data.username);
            await loadSubmissions();
        } catch (err) {
            loginError.textContent = err.message;
            loginError.classList.remove("hidden");
        } finally {
            loginBtn.disabled = false;
            loginBtn.textContent = "Unlock Dashboard 🔓";
        }
    });

    logoutBtn.addEventListener("click", async () => {
        try {
            await fetch("api/admin/logout", { method: "POST" });
        } finally {
            tbody.innerHTML = "";
            searchInput.value = "";
            closeModal();
            showLogin();
        }
    });

    refreshBtn.addEventListener("click", () => loadSubmissions());

    searchInput.addEventListener("input", () => {
        clearTimeout(searchTimer);
        searchTimer = setTimeout(loadSubmissions, 240);
    });

    clearSearchBtn.addEventListener("click", () => {
        searchInput.value = "";
        loadSubmissions();
        searchInput.focus();
    });

    modalCloseBtn.addEventListener("click", closeModal);
    modalDoneBtn.addEventListener("click", closeModal);
    detailModal.addEventListener("click", (e) => {
        if (e.target === detailModal) closeModal();
    });

    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape" && !detailModal.classList.contains("hidden")) {
            closeModal();
        }
    });

    copySubmissionBtn.addEventListener("click", async () => {
        if (!activeModalSubmission) return;
        const lines = [
            `CTF Quiz (10Q) Submission #${activeModalSubmission.id}`,
            `Participant: ${activeModalSubmission.participantName}`,
            `Submitted: ${formatDate(activeModalSubmission.submittedAt)}`,
            ""
        ];
        QUESTION_FIELDS.forEach((q, idx) => {
            lines.push(`${idx + 1}. ${q.label}`);
            lines.push(`   ${activeModalSubmission[q.key]}`);
        });

        try {
            await navigator.clipboard.writeText(lines.join("\n"));
            copySubmissionBtn.textContent = "Copied! ✓";
            setTimeout(() => {
                copySubmissionBtn.textContent = "Copy Summary";
            }, 1800);
        } catch (_) {
            copySubmissionBtn.textContent = "Copy failed";
        }
    });

    checkSession();
})();

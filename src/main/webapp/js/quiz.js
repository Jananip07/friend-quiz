/* ============================================================================
   CTF – Secret Personality Quiz (10-Question Edition for Friend)
   - Stores answers in memory ONLY while navigating between questions.
   - Persists completed submissions to MySQL / TiDB via POST api/submissions.
   ============================================================================ */

(() => {
    "use strict";

    const QUESTIONS = [
        {
            key: "favouritePerson",
            emoji: "❤️",
            label: "❤️ Who is your favourite person in this world?",
            text: "Who is your favourite person in this world?",
            placeholder: "e.g., Amma, Appa, someone special...",
            maxLength: 500,
            multiline: false
        },
        {
            key: "secretTalent",
            emoji: "🤫",
            label: "🤫 What is one secret talent you have?",
            text: "What is one secret talent you have?",
            placeholder: "Don't be shy... we won't tell 😉",
            maxLength: 500,
            multiline: false
        },
        {
            key: "irritatingPerson",
            emoji: "😂",
            label: "😂 Who is the person irritating you the most right now?",
            text: "Who is the person irritating you the most right now?",
            placeholder: "Expose them honestly 👀",
            maxLength: 500,
            multiline: false
        },
        {
            key: "biggestDream",
            emoji: "🌟",
            label: "🌟 What is your biggest dream?",
            text: "What is your biggest dream?",
            placeholder: "Dream big! Type your biggest goal in life...",
            maxLength: 1000,
            multiline: true
        },
        {
            key: "invisibleDay",
            emoji: "😎",
            label: "😎 If you could become invisible for one day, what would you do?",
            text: "If you could become invisible for one day, what would you do?",
            placeholder: "Be honest — no one's watching 👀",
            maxLength: 1000,
            multiline: true
        },
        {
            key: "dumbestLie",
            emoji: "🤡",
            label: "🤡 What is the dumbest lie you have ever told?",
            text: "What is the dumbest lie you have ever told?",
            placeholder: "We've all been there 😂",
            maxLength: 1000,
            multiline: true
        },
        {
            key: "firstMessageBored",
            emoji: "💬",
            label: "💬 Who is the first person you message when you are bored?",
            text: "Who is the first person you message when you are bored?",
            placeholder: "Drop their name...",
            maxLength: 500,
            multiline: false
        },
        {
            key: "biggestExcuse",
            emoji: "💤",
            label: "💤 What is your biggest excuse for not doing work?",
            text: "What is your biggest excuse for not doing work?",
            placeholder: "e.g., Network issue, headache, starting tomorrow...",
            maxLength: 1000,
            multiline: true
        },
        {
            key: "neverTellParents",
            emoji: "🔥",
            label: "🔥 What is one thing you would never tell your parents?",
            text: "What is one thing you would never tell your parents?",
            placeholder: "Your secret is safe... probably 😅",
            maxLength: 1000,
            multiline: true
        },
        {
            key: "knowsAllSecrets",
            emoji: "🤣",
            label: "🤣 Who knows all your secrets?",
            text: "Who knows all your secrets?",
            placeholder: "Tag your crime partner mentally 😂",
            maxLength: 500,
            multiline: false
        }
    ];

    const state = {
        participantName: "",
        consent: false,
        currentIndex: 0,
        answers: {
            favouritePerson: "",
            secretTalent: "",
            irritatingPerson: "",
            biggestDream: "",
            invisibleDay: "",
            dumbestLie: "",
            firstMessageBored: "",
            biggestExcuse: "",
            neverTellParents: "",
            knowsAllSecrets: ""
        },
        submitting: false,
        savedSubmission: null
    };

    const views = {
        welcome: document.getElementById("view-welcome"),
        quiz: document.getElementById("view-quiz"),
        reveal: document.getElementById("view-reveal"),
        final: document.getElementById("view-final")
    };

    const welcomeForm = document.getElementById("welcome-form");
    const nameInput = document.getElementById("participant-name");
    const nameError = document.getElementById("name-error");
    const consentBox = document.getElementById("consent-box");
    const consentCheckbox = document.getElementById("consent-checkbox");
    const consentError = document.getElementById("consent-error");

    const activeParticipantLabel = document.getElementById("active-participant-label");
    const questionCounter = document.getElementById("question-counter");
    const progressPercent = document.getElementById("progress-percent");
    const progressTrack = document.getElementById("progress-bar-track");
    const progressFill = document.getElementById("progress-fill");
    const stepDots = document.getElementById("step-dots");
    const questionStage = document.getElementById("question-stage");
    const questionEmoji = document.getElementById("question-emoji");
    const questionHeading = document.getElementById("question-heading");
    const questionForm = document.getElementById("question-form");
    const answerInput = document.getElementById("answer-input");
    const answerTextarea = document.getElementById("answer-textarea");
    const charCounter = document.getElementById("char-counter");
    const answerError = document.getElementById("answer-error");
    const prevBtn = document.getElementById("prev-btn");
    const nextBtn = document.getElementById("next-btn");

    const revealBtn = document.getElementById("reveal-btn");
    const revealBackBtn = document.getElementById("reveal-back-btn");
    const revealError = document.getElementById("reveal-error");

    const savedBadge = document.getElementById("saved-badge");
    const summaryList = document.getElementById("summary-list");
    const confettiBtn = document.getElementById("confetti-btn");
    const restartBtn = document.getElementById("restart-btn");
    const confettiCanvas = document.getElementById("confetti-canvas");

    function showView(name) {
        Object.entries(views).forEach(([key, el]) => {
            el.classList.toggle("active", key === name);
        });
        window.scrollTo({ top: 0, behavior: "smooth" });
    }

    function getActiveField() {
        return QUESTIONS[state.currentIndex].multiline ? answerTextarea : answerInput;
    }

    function updateCharCounter() {
        const q = QUESTIONS[state.currentIndex];
        const field = getActiveField();
        const len = Array.from(field.value).length;
        charCounter.textContent = `${len} / ${q.maxLength}`;
    }

    function renderStepDots() {
        stepDots.innerHTML = "";
        QUESTIONS.forEach((q, idx) => {
            const dot = document.createElement("span");
            dot.className = "step-dot";
            if (idx === state.currentIndex) {
                dot.classList.add("current");
            } else if (state.answers[q.key].trim().length > 0) {
                dot.classList.add("done");
            }
            stepDots.appendChild(dot);
        });
    }

    function renderQuestion(direction) {
        const q = QUESTIONS[state.currentIndex];
        const total = QUESTIONS.length;
        const num = state.currentIndex + 1;
        const pct = Math.round((num / total) * 100);

        questionCounter.textContent = `Question ${num} of ${total}`;
        progressPercent.textContent = `${pct}%`;
        progressFill.style.width = `${(num / total) * 100}%`;
        progressTrack.setAttribute("aria-valuenow", String(num));
        activeParticipantLabel.textContent = state.participantName;

        questionEmoji.textContent = q.emoji;
        questionHeading.textContent = q.text;
        answerError.textContent = "";

        if (q.multiline) {
            answerInput.classList.add("hidden");
            answerInput.classList.remove("input-error");
            answerTextarea.classList.remove("hidden");
            answerTextarea.classList.remove("input-error");
            answerTextarea.maxLength = q.maxLength;
            answerTextarea.placeholder = q.placeholder;
            answerTextarea.value = state.answers[q.key];
        } else {
            answerTextarea.classList.add("hidden");
            answerTextarea.classList.remove("input-error");
            answerInput.classList.remove("hidden");
            answerInput.classList.remove("input-error");
            answerInput.maxLength = q.maxLength;
            answerInput.placeholder = q.placeholder;
            answerInput.value = state.answers[q.key];
        }

        prevBtn.textContent = state.currentIndex === 0 ? "← Welcome" : "← Back";
        nextBtn.textContent = state.currentIndex === total - 1 ? "Finish ✨" : "Next →";

        renderStepDots();
        updateCharCounter();

        questionStage.classList.remove("slide-next", "slide-prev");
        void questionStage.offsetWidth;
        questionStage.classList.add(direction === "prev" ? "slide-prev" : "slide-next");

        requestAnimationFrame(() => {
            getActiveField().focus();
        });
    }

    function saveCurrentDraft() {
        const q = QUESTIONS[state.currentIndex];
        state.answers[q.key] = getActiveField().value;
    }

    nameInput.addEventListener("input", () => {
        nameInput.classList.remove("input-error");
        nameError.textContent = "";
    });

    consentCheckbox.addEventListener("change", () => {
        consentBox.classList.remove("error");
        consentError.textContent = "";
    });

    welcomeForm.addEventListener("submit", (e) => {
        e.preventDefault();
        let valid = true;

        const trimmedName = nameInput.value.trim();
        if (!trimmedName) {
            nameError.textContent = "Please enter your name before we begin! 😄";
            nameInput.classList.remove("input-error");
            void nameInput.offsetWidth;
            nameInput.classList.add("input-error");
            nameInput.focus();
            valid = false;
        } else if (Array.from(trimmedName).length > 120) {
            nameError.textContent = "Name must be 120 characters or fewer.";
            nameInput.classList.add("input-error");
            valid = false;
        }

        if (!consentCheckbox.checked) {
            consentError.textContent = "Please confirm that you agree to save your answers in MySQL.";
            consentBox.classList.remove("error");
            void consentBox.offsetWidth;
            consentBox.classList.add("error");
            valid = false;
        }

        if (!valid) return;

        state.participantName = trimmedName;
        state.consent = true;
        state.currentIndex = 0;
        showView("quiz");
        renderQuestion("next");
    });

    [answerInput, answerTextarea].forEach((el) => {
        el.addEventListener("input", () => {
            saveCurrentDraft();
            updateCharCounter();
            el.classList.remove("input-error");
            answerError.textContent = "";
        });
    });

    answerTextarea.addEventListener("keydown", (e) => {
        if (e.key === "Enter" && !e.shiftKey) {
            e.preventDefault();
            questionForm.requestSubmit();
        }
    });

    prevBtn.addEventListener("click", () => {
        saveCurrentDraft();
        if (state.currentIndex === 0) {
            showView("welcome");
            return;
        }
        state.currentIndex -= 1;
        renderQuestion("prev");
    });

    questionForm.addEventListener("submit", (e) => {
        e.preventDefault();
        const q = QUESTIONS[state.currentIndex];
        const field = getActiveField();
        const trimmed = field.value.trim();

        if (!trimmed) {
            answerError.textContent = "Hey! Don't leave this blank — answer honestly 😅";
            field.classList.remove("input-error");
            void field.offsetWidth;
            field.classList.add("input-error");
            field.focus();
            return;
        }

        if (Array.from(trimmed).length > q.maxLength) {
            answerError.textContent = `Please keep your answer within ${q.maxLength} characters.`;
            field.classList.add("input-error");
            return;
        }

        state.answers[q.key] = trimmed;

        if (state.currentIndex < QUESTIONS.length - 1) {
            state.currentIndex += 1;
            renderQuestion("next");
        } else {
            revealError.classList.add("hidden");
            revealError.textContent = "";
            showView("reveal");
        }
    });

    revealBackBtn.addEventListener("click", () => {
        showView("quiz");
        renderQuestion("prev");
    });

    revealBtn.addEventListener("click", async () => {
        if (state.submitting) return;

        state.submitting = true;
        revealBtn.disabled = true;
        revealBackBtn.disabled = true;
        revealError.classList.add("hidden");
        revealError.textContent = "";
        revealBtn.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>Saving to secret DB... 😅</span>`;

        const payload = {
            participantName: state.participantName,
            consent: state.consent,
            ...state.answers
        };

        try {
            const response = await fetch("api/submissions", {
                method: "POST",
                headers: {
                    "Content-Type": "application/json; charset=UTF-8",
                    "Accept": "application/json"
                },
                body: JSON.stringify(payload)
            });

            let data = null;
            try {
                data = await response.json();
            } catch (_) {
                data = null;
            }

            if (!response.ok) {
                const msg = (data && data.error)
                    ? data.error
                    : `Server returned error ${response.status}. Your answers could not be saved to MySQL.`;
                throw new Error(msg);
            }

            state.savedSubmission = data;
            renderFinalScreen(data);
            showView("final");
            launchConfetti();
        } catch (err) {
            revealError.textContent = `Could not save to MySQL: ${err.message}`;
            revealError.classList.remove("hidden");
        } finally {
            state.submitting = false;
            revealBtn.disabled = false;
            revealBackBtn.disabled = false;
            revealBtn.textContent = "Reveal the result 😬";
        }
    });

    function formatTimestamp(isoString) {
        if (!isoString) return "";
        const d = new Date(isoString);
        if (Number.isNaN(d.getTime())) return isoString;
        return d.toLocaleString(undefined, {
            year: "numeric",
            month: "short",
            day: "numeric",
            hour: "2-digit",
            minute: "2-digit"
        });
    }

    function renderFinalScreen(serverRecord) {
        const idText = serverRecord && serverRecord.id ? `#${serverRecord.id}` : "";
        const timeText = serverRecord && serverRecord.submittedAt ? formatTimestamp(serverRecord.submittedAt) : "";
        const parts = ["✅ Saved in MySQL"];
        if (idText) parts.push(`Submission ${idText}`);
        if (timeText) parts.push(timeText);
        savedBadge.textContent = parts.join(" · ");

        summaryList.innerHTML = "";
        QUESTIONS.forEach((q, idx) => {
            const item = document.createElement("div");
            item.className = "summary-item";
            item.style.animationDelay = `${idx * 55}ms`;

            const qEl = document.createElement("div");
            qEl.className = "summary-q";
            qEl.textContent = `${idx + 1}. ${q.label}`;

            const aEl = document.createElement("div");
            aEl.className = "summary-a";
            aEl.textContent = state.answers[q.key];

            item.appendChild(qEl);
            item.appendChild(aEl);
            summaryList.appendChild(item);
        });
    }

    confettiBtn.addEventListener("click", launchConfetti);

    restartBtn.addEventListener("click", () => {
        state.participantName = "";
        state.consent = false;
        state.currentIndex = 0;
        state.savedSubmission = null;
        QUESTIONS.forEach((q) => {
            state.answers[q.key] = "";
        });

        nameInput.value = "";
        consentCheckbox.checked = false;
        nameError.textContent = "";
        consentError.textContent = "";
        revealError.classList.add("hidden");
        stopConfetti();
        showView("welcome");
    });

    let confettiParticles = [];
    let confettiRaf = null;
    const CONFETTI_COLORS = ["#00f5ff", "#a855f7", "#3b82f6", "#ec4899", "#fbbf24", "#34d399"];

    function resizeCanvas() {
        confettiCanvas.width = window.innerWidth;
        confettiCanvas.height = window.innerHeight;
    }

    window.addEventListener("resize", resizeCanvas);
    resizeCanvas();

    function launchConfetti() {
        resizeCanvas();
        for (let i = 0; i < 145; i++) {
            const angle = Math.random() * Math.PI * 2;
            const speed = 3 + Math.random() * 8;
            confettiParticles.push({
                x: confettiCanvas.width * (0.2 + Math.random() * 0.6),
                y: confettiCanvas.height * (0.1 + Math.random() * 0.25),
                vx: Math.cos(angle) * speed,
                vy: Math.sin(angle) * speed - 4,
                size: 5 + Math.random() * 7,
                color: CONFETTI_COLORS[Math.floor(Math.random() * CONFETTI_COLORS.length)],
                rotation: Math.random() * 360,
                vr: (Math.random() - 0.5) * 12,
                life: 1,
                decay: 0.004 + Math.random() * 0.005,
                shape: Math.random() > 0.45 ? "rect" : "circle"
            });
        }
        if (!confettiRaf) {
            confettiRaf = requestAnimationFrame(tickConfetti);
        }
    }

    function tickConfetti() {
        const ctx = confettiCanvas.getContext("2d");
        ctx.clearRect(0, 0, confettiCanvas.width, confettiCanvas.height);

        confettiParticles = confettiParticles.filter((p) => p.life > 0 && p.y < confettiCanvas.height + 30);

        for (const p of confettiParticles) {
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.16;
            p.vx *= 0.992;
            p.rotation += p.vr;
            p.life -= p.decay;

            ctx.save();
            ctx.globalAlpha = Math.max(0, p.life);
            ctx.translate(p.x, p.y);
            ctx.rotate((p.rotation * Math.PI) / 180);
            ctx.fillStyle = p.color;
            if (p.shape === "rect") {
                ctx.fillRect(-p.size / 2, -p.size / 3, p.size, p.size * 0.66);
            } else {
                ctx.beginPath();
                ctx.arc(0, 0, p.size / 2.4, 0, Math.PI * 2);
                ctx.fill();
            }
            ctx.restore();
        }

        confettiRaf = confettiParticles.length > 0 ? requestAnimationFrame(tickConfetti) : null;
    }

    function stopConfetti() {
        confettiParticles = [];
        if (confettiRaf) {
            cancelAnimationFrame(confettiRaf);
            confettiRaf = null;
        }
        confettiCanvas.getContext("2d").clearRect(0, 0, confettiCanvas.width, confettiCanvas.height);
    }
})();

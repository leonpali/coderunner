"use strict";

const MAX_FILE_CHARS = 64_000;
const MAX_FILES = 21;
const POLL_INTERVAL_MS = 1000;

const STATUS_LABELS = {
    SUCCESS: "Success",
    COMPILE_ERROR: "Compile error",
    RUNTIME_ERROR: "Runtime error",
    TIMEOUT: "Timed out",
    INTERNAL_ERROR: "Internal error",
};

const STATE_LABELS = { QUEUED: "Queued", RUNNING: "Running", FINISHED: "Finished" };

const staged = new Map();
/** Language id → { id, name, entryFile, extensions }, from GET api/v1/languages. */
const languages = new Map();

const form = document.getElementById("submit-form");
const dropzone = document.getElementById("dropzone");
const fileInput = document.getElementById("file-input");
const fileList = document.getElementById("file-list");
const stdinField = document.getElementById("stdin");
const submitButton = document.getElementById("submit");
const formError = document.getElementById("form-error");
const jobList = document.getElementById("jobs");
const noJobs = document.getElementById("no-jobs");
const jobTemplate = document.getElementById("job-template");
const languageSelect = document.getElementById("language");
const extensionsLabel = document.getElementById("extensions");
const entryFileLabel = document.getElementById("entry-file");

loadLanguages();

languageSelect.addEventListener("change", () => {
    const language = currentLanguage();
    for (const name of staged.keys()) {
        if (!hasExtension(name, language)) staged.delete(name);
    }
    showLanguage();
    showFormError("");
    renderStagedFiles();
});

document.getElementById("choose-files").addEventListener("click", () => fileInput.click());

fileInput.addEventListener("change", () => {
    addFiles(fileInput.files);
    fileInput.value = "";
});

// Without this, dropping a file outside the zone makes the browser navigate to it.
for (const type of ["dragover", "drop"]) {
    window.addEventListener(type, (e) => e.preventDefault());
}

let dragDepth = 0;
dropzone.addEventListener("dragenter", () => {
    dragDepth++;
    dropzone.classList.add("dragging");
});
dropzone.addEventListener("dragleave", () => {
    dragDepth = Math.max(0, dragDepth - 1);
    if (dragDepth === 0) dropzone.classList.remove("dragging");
});
dropzone.addEventListener("drop", (e) => {
    dragDepth = 0;
    dropzone.classList.remove("dragging");
    addFiles(e.dataTransfer.files);
});

form.addEventListener("submit", async (e) => {
    e.preventDefault();
    await submitJob();
});

async function loadLanguages() {
    try {
        const response = await fetch("api/v1/languages");
        if (!response.ok) throw new Error(`${response.status} ${response.statusText}`);
        for (const language of await response.json()) languages.set(language.id, language);
    } catch (err) {
        showFormError(`Could not load the supported languages: ${err.message}`);
        return;
    }
    languageSelect.replaceChildren(
        ...[...languages.values()].map((l) => el("option", { value: l.id, textContent: l.name })));
    languageSelect.disabled = false;
    showLanguage();
    renderStagedFiles();
}

function currentLanguage() {
    return languages.get(languageSelect.value);
}

function showLanguage() {
    const language = currentLanguage();
    extensionsLabel.replaceChildren(...language.extensions.flatMap((ext, i) =>
        [i > 0 ? " or " : null, el("code", { textContent: ext })].filter(Boolean)));
    entryFileLabel.textContent = language.entryFile;
    fileInput.accept = language.extensions.join(",");
}

function hasExtension(name, language) {
    return language.extensions.some((ext) => name.endsWith(ext));
}

function switchLanguageFor(fileName) {
    if (staged.size > 0 || hasExtension(fileName, currentLanguage())) return;
    const matches = [...languages.values()].filter((l) => hasExtension(fileName, l));
    if (matches.length !== 1) return;
    languageSelect.value = matches[0].id;
    showLanguage();
}

function addFiles(fileListLike) {
    const language = currentLanguage();
    if (!language) return;
    const files = [...fileListLike];
    if (files.length > 0) switchLanguageFor(files[0].name);
    const problems = [];
    for (const file of files) {
        if (!hasExtension(file.name, currentLanguage())) {
            const { name, extensions } = currentLanguage();
            problems.push(`${file.name}: only ${extensions.join(" and ")} files are supported for ${name}`);
        } else if (file.size > MAX_FILE_CHARS) {
            problems.push(`${file.name}: larger than ${MAX_FILE_CHARS / 1000} KB`);
        } else if (!staged.has(file.name) && staged.size >= MAX_FILES) {
            problems.push(`${file.name}: at most ${MAX_FILES} files per run`);
        } else {
            staged.set(file.name, file);
        }
    }
    showFormError(problems.join("\n"));
    renderStagedFiles();
}

function entryPointName() {
    if (staged.size === 1) return staged.keys().next().value;
    const { entryFile } = currentLanguage();
    return staged.has(entryFile) ? entryFile : null;
}

function renderStagedFiles() {
    fileList.replaceChildren();
    const entry = entryPointName();
    for (const [name, file] of staged) {
        const remove = el("button", { type: "button", className: "button ghost", textContent: "Remove" });
        remove.setAttribute("aria-label", `Remove ${name}`);
        remove.addEventListener("click", () => {
            staged.delete(name);
            renderStagedFiles();
        });
        fileList.append(el("li", { className: "file-item" }, [
            el("span", { className: "file-name", textContent: name }),
            name === entry ? el("span", { className: "tag", textContent: "entry point" }) : null,
            el("span", { className: "file-size", textContent: formatBytes(file.size) }),
            remove,
        ]));
    }
    const missingMain = staged.size > 1 && entry === null;
    submitButton.disabled = staged.size === 0 || missingMain;
    if (missingMain) showFormError(`When uploading several files, one of them must be ${currentLanguage().entryFile}.`);
    else if (formError.textContent.startsWith("When uploading several files")) showFormError("");
}

async function submitJob() {
    showFormError("");
    submitButton.disabled = true;
    const language = currentLanguage();
    try {
        const files = {};
        for (const [name, file] of staged) files[name] = await file.text();
        const response = await fetch("api/v1/jobs", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ language: language.id, files, stdin: stdinField.value }),
        });
        const body = await response.json().catch(() => ({}));
        if (!response.ok) {
            showFormError(errorMessage(body, response));
            return;
        }
        const card = addJobCard(body, language, [...staged.keys()]);
        staged.clear();
        renderStagedFiles();
        poll(body.id, card);
    } catch (err) {
        showFormError(`Could not reach the server: ${err.message}`);
    } finally {
        submitButton.disabled = staged.size === 0;
    }
}

function addJobCard(job, language, fileNames) {
    const card = jobTemplate.content.firstElementChild.cloneNode(true);
    card.querySelector(".job-id-value").textContent = job.id;
    card.querySelector(".job-files").textContent = `${language.name} · ${fileNames.join(", ")}`;
    const copy = card.querySelector(".copy");
    copy.addEventListener("click", async () => {
        try {
            await navigator.clipboard.writeText(job.id);
            copy.textContent = "Copied";
        } catch {
            copy.textContent = "Copy failed";
        }
        setTimeout(() => (copy.textContent = "Copy"), 1500);
    });
    jobList.prepend(card);
    noJobs.hidden = true;
    renderJob(card, job);
    return card;
}

async function poll(id, card) {
    try {
        const response = await fetch(`api/v1/jobs/${encodeURIComponent(id)}`);
        const body = await response.json().catch(() => ({}));
        if (!response.ok) {
            showJobError(card, errorMessage(body, response));
            return;
        }
        renderJob(card, body);
        if (body.state === "FINISHED") return;
    } catch (err) {
        showJobError(card, `Lost connection, retrying… (${err.message})`);
    }
    setTimeout(() => poll(id, card), POLL_INTERVAL_MS);
}

function renderJob(card, job) {
    card.querySelector(".job-error").hidden = true;
    setBadge(card.querySelector(".state"), job.state, STATE_LABELS[job.state] ?? job.state);
    const result = job.result;
    if (!result) return;

    card.querySelector(".job-result").hidden = false;
    setBadge(card.querySelector(".status"), result.status, STATUS_LABELS[result.status] ?? result.status);
    card.querySelector(".exit-code").textContent = result.exitCode ?? "–";
    card.querySelector(".duration").textContent = formatDuration(result.durationMs);
    card.querySelector(".finished-at").textContent = job.finishedAt
        ? new Date(job.finishedAt).toLocaleTimeString()
        : "–";
    setOutput(card.querySelector(".stdout"), result.stdout);
    setOutput(card.querySelector(".stderr"), result.stderr);
}

function setBadge(badge, cssClass, label) {
    badge.className = `badge ${badge.classList.contains("state") ? "state" : "status"} ${cssClass}`;
    badge.textContent = label;
}

function setOutput(pre, text) {
    const empty = !text;
    pre.textContent = empty ? "(empty)" : text;
    pre.classList.toggle("empty-output", empty);
}

function showFormError(message) {
    formError.textContent = message;
    formError.hidden = !message;
}

function showJobError(card, message) {
    const error = card.querySelector(".job-error");
    error.textContent = message;
    error.hidden = false;
}

function errorMessage(body, response) {
    if (body.error) return body.error;
    if (Array.isArray(body.violations) && body.violations.length) {
        return body.violations.map((v) => `${v.field}: ${v.message}`).join("\n");
    }
    return `Request failed (${response.status} ${response.statusText})`;
}

function formatBytes(bytes) {
    return bytes < 1024 ? `${bytes} B` : `${(bytes / 1024).toFixed(1)} KB`;
}

function formatDuration(ms) {
    if (ms == null) return "–";
    return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(2)} s`;
}

function el(tag, props = {}, children = []) {
    const node = Object.assign(document.createElement(tag), props);
    node.append(...children.filter(Boolean));
    return node;
}

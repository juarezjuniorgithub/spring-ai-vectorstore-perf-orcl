const apiBase = "/api";
const feedbackTimers = new WeakMap();

const elements = {
    statusMessage: document.querySelector("#status-message"),
    statusLine: document.querySelector(".status-line"),
    databaseWarning: document.querySelector("#database-warning"),
    statusBody: document.querySelector("#status-body"),
    metricTables: document.querySelector("#metric-tables"),
    metricIndexes: document.querySelector("#metric-indexes"),
    metricDocuments: document.querySelector("#metric-documents"),
    resultList: document.querySelector("#result-list"),
    rawOutput: document.querySelector("#raw-output"),
    ragAnswer: document.querySelector("#rag-answer")
};

document.addEventListener("DOMContentLoaded", () => {
    bind("#bootstrap-form", "submit", runBootstrap);
    bind("#text-search-form", "submit", runTextSearch);
    bind("#delete-form", "submit", deleteDocuments);
    bind("[data-action='store-details']", "click", inspectStore);
    bind("#document-form", "submit", addDocument);
    bind("#rag-form", "submit", askRag);

    document.querySelectorAll("[data-action='refresh-status']").forEach((button) => {
        button.addEventListener("click", () => refreshStatus(button));
    });
    document.querySelectorAll("[data-action='bootstrap-recreate']").forEach((button) => {
        button.addEventListener("click", () => runBootstrap(null, true, button));
    });
    bind("[data-action='clear-results']", "click", clearResults);

    refreshStatus();
});

async function runBootstrap(event, forceRecreate = false, triggerButton = event?.submitter) {
    if (event) {
        event.preventDefault();
    }
    const recreate = forceRecreate || checkedValueOf("#bootstrap-recreate", true);
    await withBusy("Bootstrapping scenario tables and ingesting PDF chunks...", async () => {
        const data = await requestJson(`${apiBase}/scenarios/bootstrap?recreate=${recreate}`, { method: "POST" });
        renderStatusRows(data);
        const refreshedStatus = await requestJson(`${apiBase}/scenarios`);
        renderWarnings(refreshedStatus.warnings);
        renderOperationResult("Bootstrap completed", `${data.length} scenario statuses returned. Review row counts, index readiness, and any database notices below.`);
        renderRaw({ statuses: data, warnings: refreshedStatus.warnings || [] });
        setStatus(refreshedStatus.warnings?.length ? "Bootstrap completed with database notices shown below."
            : "Bootstrap completed. Review the results at the bottom of this page.", false);
    }, triggerButton);
}

async function refreshStatus(triggerButton) {
    await withBusy("Refreshing scenario status...", async () => {
        const data = await requestJson(`${apiBase}/scenarios`);
        renderStatusRows(data.status);
        renderWarnings(data.warnings);
        renderRaw(data);
        setStatus("Scenario status refreshed.", false);
    }, triggerButton);
}

async function runTextSearch(event) {
    event.preventDefault();
    const scenario = valueOf("#text-scenario");
    const body = compactBody({
        query: valueOf("#text-query"),
        topK: numberValueOf("#text-top-k"),
        category: valueOf("#text-category"),
        similarityThreshold: numberValueOf("#text-threshold"),
        filterExpression: valueOf("#text-filter"),
        exact: checkedValueOf("#text-exact", false)
    });

    await withBusy(`Running ${scenario} search...`, async () => {
        const data = await requestJson(`${apiBase}/scenarios/${scenario}/search`, postJson(body));
        renderDocuments(data, `${scenario} search results`);
        renderRaw(data);
        setStatus(`Search completed for ${scenario}. Results are shown at the bottom of the page.`, false);
    }, event.submitter);
}

async function inspectStore(event) {
    await withBusy("Inspecting OracleVectorStore...", async () => {
        const data = await requestJson(`${apiBase}/scenarios/${valueOf("#text-scenario")}/store`);
        renderRaw(data);
        renderOperationResult("OracleVectorStore details", `${data.implementation} · ${data.table} · ${data.nativeClient}`);
    }, event.currentTarget);
}

async function deleteDocuments(event) {
    event.preventDefault();
    await withBusy("Deleting documents through OracleVectorStore...", async () => {
        const ids = valueOf("#delete-ids").split(",").map(id => id.trim()).filter(Boolean);
        const body = ids.length ? { ids } : { category: valueOf("#delete-category") };
        await requestJson(`${apiBase}/scenarios/${valueOf("#document-scenario")}/documents`,
            { ...postJson(body), method: "DELETE" });
        renderRaw({ deleted: body, scenario: valueOf("#document-scenario") });
        renderOperationResult("Delete completed", "The selected IDs or category were processed.");
    }, event.submitter);
}

async function addDocument(event) {
    event.preventDefault();
    const scenario = valueOf("#document-scenario");
    const body = compactBody({
        content: valueOf("#document-content"),
        category: valueOf("#document-category"),
        id: valueOf("#document-id")
    });

    await withBusy(`Adding document to ${scenario}...`, async () => {
        body.metadata = JSON.parse(valueOf("#document-metadata") || "{}");
        const inserted = await requestJson(`${apiBase}/scenarios/${scenario}/documents`, postJson(body));
        const status = await requestJson(`${apiBase}/scenarios`);
        renderStatusRows(status.status);
        renderOperationResult("Document added", `A document was inserted into ${scenario}. Scenario status was refreshed.`);
        renderRaw({ ...inserted, refreshedStatus: status.status });
        setStatus(`Document added to ${scenario}. Results are shown at the bottom of the page.`, false);
    }, event.submitter);
}

async function askRag(event) {
    event.preventDefault();
    const body = compactBody({
        question: valueOf("#rag-question"),
        topK: numberValueOf("#rag-top-k"),
        scenarioId: valueOf("#rag-scenario"),
        category: valueOf("#rag-category"),
        similarityThreshold: numberValueOf("#rag-threshold"),
        filterExpression: valueOf("#rag-filter"),
        exact: checkedValueOf("#rag-exact", false)
    });

    await withBusy("Retrieving chunks and asking the chat model...", async () => {
        const data = await requestJson(`${apiBase}/rag/ask`, postJson(body));
        renderRagAnswer(data);
        renderDocuments(data.sources || [], "RAG source chunks");
        renderRaw(data);
        setStatus("RAG answer generated. Answer and sources are shown at the bottom of the page.", false);
    }, event.submitter);
}

async function requestJson(url, options = {}) {
    const response = await fetch(url, options);
    if (response.status === 204) {
        return null;
    }
    const text = await response.text();
    const payload = text ? JSON.parse(text) : null;
    if (!response.ok) {
        throw new Error(payload?.error || `${response.status} ${response.statusText}`);
    }
    return payload;
}

function postJson(body, expectJson = true) {
    const options = {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body)
    };
    if (!expectJson) {
        options.headers.Accept = "application/json";
    }
    return options;
}

async function withBusy(message, task, triggerButton) {
    setStatus(message, false);
    const isInteractiveOperation = Boolean(triggerButton);
    if (isInteractiveOperation) {
        setButtonsDisabled(true);
    }
    setButtonFeedback(triggerButton, "is-busy");
    try {
        await task();
        setButtonFeedback(triggerButton, "is-complete");
    } catch (error) {
        setStatus(error.message, true);
        renderOperationResult("Operation failed", error.message);
        renderRaw({ error: error.message });
        setButtonFeedback(triggerButton, "is-error");
    } finally {
        if (isInteractiveOperation) {
            setButtonsDisabled(false);
        }
    }
}

function renderStatusRows(statusRows = []) {
    if (!Array.isArray(statusRows) || statusRows.length === 0) {
        if (elements.statusBody) {
            elements.statusBody.innerHTML = `<tr><td colspan="6">No status rows returned.</td></tr>`;
        }
        updateMetrics([]);
        return;
    }

    if (elements.statusBody) {
        elements.statusBody.replaceChildren(...statusRows.map((row) => {
            const tr = document.createElement("tr");
            tr.append(
                cell(row.id),
                cell(row.metric),
                cell(row.indexStrategy),
                statusCell(row.tableExists),
                row.indexStrategy === "NONE" ? cell("Not applicable") : statusCell(row.indexExists),
                cell(row.documentCount)
            );
            return tr;
        }));
    }
    updateMetrics(statusRows);
}

function updateMetrics(statusRows) {
    const tables = statusRows.filter((row) => row.tableExists).length;
    const indexes = statusRows.filter((row) => row.indexExists).length;
    const documents = statusRows.reduce((total, row) => total + Number(row.documentCount || 0), 0);
    setText(elements.metricTables, tables || "-");
    setText(elements.metricIndexes, indexes || "-");
    setText(elements.metricDocuments, documents || "-");
}

function renderDocuments(documents = [], heading) {
    if (!elements.resultList) {
        return;
    }
    if (!Array.isArray(documents) || documents.length === 0) {
        elements.resultList.innerHTML = `<p class="empty-state">No documents returned.</p>`;
        return;
    }

    elements.resultList.replaceChildren(...documents.map((source, index) => {
        const article = document.createElement("article");
        article.className = "result-record";

        const meta = document.createElement("div");
        meta.innerHTML = `<span class="rank">Rank ${index + 1}</span><span class="distance"></span>`;
        meta.querySelector(".distance").textContent = `Distance ${formatDistance(source.distance)} · Score ${formatDistance(source.score)}`;

        const body = document.createElement("div");
        const title = document.createElement("h4");
        title.textContent = `${heading} · ${source.category || "uncategorized"}`;
        const content = document.createElement("p");
        content.textContent = trimText(source.content || "", 460);
        const identifier = document.createElement("p");
        identifier.textContent = `ID: ${source.id}`;
        body.append(title, identifier, content);

        article.append(meta, body);
        return article;
    }));
}

function renderOperationResult(title, message) {
    if (!elements.resultList) {
        return;
    }
    const article = document.createElement("article");
    article.className = "result-record operation-result";
    const meta = document.createElement("div");
    meta.innerHTML = `<span class="rank">Result</span><span class="distance">Completed</span>`;
    const body = document.createElement("div");
    const heading = document.createElement("h4");
    heading.textContent = title;
    const content = document.createElement("p");
    content.textContent = message;
    body.append(heading, content);
    article.append(meta, body);
    elements.resultList.replaceChildren(article);
}

function renderRagAnswer(answer) {
    if (!elements.ragAnswer) {
        return;
    }
    if (!answer) {
        elements.ragAnswer.innerHTML = `<p class="empty-state">No answer returned.</p>`;
        return;
    }

    elements.ragAnswer.replaceChildren();
    const title = document.createElement("h4");
    title.textContent = answer.question || "RAG answer";
    const text = document.createElement("p");
    text.textContent = answer.answer || "No answer text returned.";
    const sources = document.createElement("ul");
    sources.className = "source-list";
    (answer.sources || []).forEach((source, index) => {
        const item = document.createElement("li");
        item.textContent = `Source ${index + 1}: ${source.category}, distance ${formatDistance(source.distance)}`;
        sources.append(item);
    });
    elements.ragAnswer.append(title, text, sources);
}

function renderRaw(data) {
    if (elements.rawOutput) {
        elements.rawOutput.textContent = JSON.stringify(data ?? {}, null, 2);
    }
}

function clearResults() {
    if (elements.resultList) {
        elements.resultList.innerHTML = `<p class="empty-state">Run an operation to see results here.</p>`;
    }
    renderRaw({});
}

function setStatus(message, isError) {
    setText(elements.statusMessage, message);
    elements.statusLine?.classList.toggle("is-error", isError);
}

function renderWarnings(warnings = []) {
    if (!elements.databaseWarning) {
        return;
    }
    const messages = Array.isArray(warnings) ? warnings.filter(Boolean) : [];
    elements.databaseWarning.hidden = messages.length === 0;
    elements.databaseWarning.textContent = messages.join(" ");
}

function setButtonsDisabled(disabled) {
    document.querySelectorAll("button[data-operation]").forEach((button) => {
        button.disabled = disabled;
    });
}

function setButtonFeedback(button, state) {
    if (!button) {
        return;
    }
    const existingTimer = feedbackTimers.get(button);
    if (existingTimer) {
        window.clearTimeout(existingTimer);
    }
    button.classList.remove("is-busy", "is-complete", "is-error");
    button.classList.add(state);
    if (state !== "is-busy") {
        feedbackTimers.set(button, window.setTimeout(() => {
            button.classList.remove("is-complete", "is-error");
        }, 1800));
    }
}

function bind(selector, eventName, handler) {
    const element = document.querySelector(selector);
    if (element) {
        element.addEventListener(eventName, handler);
    }
}

function cell(value) {
    const td = document.createElement("td");
    td.textContent = value ?? "";
    return td;
}

function statusCell(value) {
    const td = document.createElement("td");
    const status = document.createElement("span");
    status.className = `status ${value ? "ready" : "missing"}`;
    status.textContent = value ? "Ready" : "Missing";
    td.append(status);
    return td;
}

function valueOf(selector) {
    return document.querySelector(selector)?.value.trim() || "";
}

function checkedValueOf(selector, defaultValue) {
    return document.querySelector(selector)?.checked ?? defaultValue;
}

function numberValueOf(selector) {
    return Number(document.querySelector(selector)?.value || 0);
}

function setText(element, value) {
    if (element) {
        element.textContent = value;
    }
}

function compactBody(body) {
    return Object.fromEntries(Object.entries(body).filter(([, value]) => value !== ""));
}

function trimText(text, length) {
    return text.length <= length ? text : `${text.slice(0, length)}...`;
}

function formatDistance(distance) {
    const value = Number(distance);
    return Number.isFinite(value) ? value.toFixed(6) : "-";
}

(() => {
  const DEFAULT_API_URL = "https://mikesteigerwald.com/api/sheet.php";
  const STORAGE_KEY_URL = "tapboard.apiUrl";
  const STORAGE_KEY_ID = "tapboard.sheetId";

  const urlParams = new URLSearchParams(window.location.search);
  const initialSheetId = (urlParams.get("id") || localStorage.getItem(STORAGE_KEY_ID) || "").trim();
  const initialApiUrl = (urlParams.get("api") || localStorage.getItem(STORAGE_KEY_URL) || DEFAULT_API_URL).trim();

  const state = {
    apiUrl: initialApiUrl,
    sheetId: initialSheetId,
    buttons: [],
    tapCounts: new Map(),
    logs: []
  };

  const els = {
    connectionBadge: document.getElementById("connection-badge"),
    reloadBtn: document.getElementById("reload-btn"),
    toggleConfigBtn: document.getElementById("toggle-config-btn"),
    configPanel: document.getElementById("api-config-panel"),
    configForm: document.getElementById("api-config-form"),
    apiUrlInput: document.getElementById("api-url-input"),
    sheetIdInput: document.getElementById("sheet-id-input"),
    resetApiBtn: document.getElementById("reset-api-btn"),
    activeEndpointLabel: document.getElementById("active-endpoint-label"),
    buttonCountLabel: document.getElementById("button-count-label"),
    errorBanner: document.getElementById("error-banner"),
    buttonGrid: document.getElementById("button-grid"),
    clearLogBtn: document.getElementById("clear-log-btn"),
    lastResponseCard: document.getElementById("last-response-card"),
    lastStatusBadge: document.getElementById("last-status-badge"),
    lastTapTime: document.getElementById("last-tap-time"),
    lastPayloadPreview: document.getElementById("last-payload-preview"),
    tapLogList: document.getElementById("tap-log-list")
  };

  els.apiUrlInput.value = state.apiUrl;
  els.sheetIdInput.value = state.sheetId;

  function buildTargetUrl() {
    const base = state.apiUrl.trim();
    if (!state.sheetId || /[?&]id=/.test(base)) {
      return base;
    }
    const separator = base.includes("?") ? "&" : "?";
    return `${base}${separator}id=${encodeURIComponent(state.sheetId)}`;
  }

  function needsSheetId(url) {
    return url.includes("sheet.php") && !/[?&]id=/.test(url);
  }

  function setStatus(kind, text) {
    els.connectionBadge.className = `status-pill status-${kind}`;
    els.connectionBadge.textContent = text;
  }

  function showError(message) {
    if (!message) {
      els.errorBanner.hidden = true;
      els.errorBanner.textContent = "";
      return;
    }
    els.errorBanner.hidden = false;
    els.errorBanner.textContent = message;
  }

  function renderLoadingSkeletons() {
    els.buttonGrid.innerHTML = "";
    for (let i = 0; i < 6; i += 1) {
      const card = document.createElement("div");
      card.className = "skeleton-card";
      card.setAttribute("aria-hidden", "true");
      els.buttonGrid.appendChild(card);
    }
  }

  function unwrapErrorResponse(data) {
    if (data && typeof data === "object" && !Array.isArray(data) && data.status === "error") {
      throw new Error(data.message || "API returned an error status.");
    }
  }

  /**
   * Normalizes a collection of button definitions from varied API payload shapes.
   */
  function normalizeButtons(raw) {
    unwrapErrorResponse(raw);

    const list = Array.isArray(raw)
      ? raw
      : Array.isArray(raw?.buttons)
        ? raw.buttons
        : Array.isArray(raw?.items)
          ? raw.items
          : Array.isArray(raw?.data)
            ? raw.data
            : Array.isArray(raw?.rows)
              ? raw.rows
              : Array.isArray(raw?.values)
                ? raw.values
                : null;

    if (!list) {
      throw new Error("API response did not contain a button array.");
    }

    return list.map((item, idx) => {
      if (typeof item === "string") {
        return {
          id: `btn-${idx + 1}`,
          label: item,
          category: "Action",
          color: "#2563eb",
          description: ""
        };
      }

      if (Array.isArray(item)) {
        const first = item[0] ?? `Button ${idx + 1}`;
        return {
          id: `btn-${idx + 1}`,
          label: String(first),
          category: item[1] ? String(item[1]) : "Action",
          color: "#2563eb",
          description: item[2] ? String(item[2]) : ""
        };
      }

      const label =
        item?.label ?? item?.text ?? item?.title ?? item?.name ?? item?.button ?? `Button ${idx + 1}`;
      return {
        id: String(item?.id ?? `btn-${idx + 1}`),
        label: String(label),
        category: item?.category ? String(item.category) : "Action",
        color: item?.color ? String(item.color) : "#2563eb",
        description: item?.description ? String(item.description) : ""
      };
    });
  }

  function renderButtons() {
    els.buttonGrid.innerHTML = "";
    els.buttonCountLabel.textContent = `(${state.buttons.length} buttons)`;

    if (state.buttons.length === 0) {
      const empty = document.createElement("p");
      empty.className = "empty-log";
      empty.textContent = "No button definitions were returned by the API.";
      els.buttonGrid.appendChild(empty);
      return;
    }

    state.buttons.forEach((btnDef) => {
      const button = document.createElement("button");
      button.type = "button";
      button.className = "action-button";
      button.style.setProperty("--btn-color", btnDef.color);
      button.dataset.buttonId = btnDef.id;
      button.dataset.buttonLabel = btnDef.label;

      const topRow = document.createElement("div");
      topRow.className = "btn-top-row";

      const categorySpan = document.createElement("span");
      categorySpan.className = "btn-category";
      categorySpan.textContent = btnDef.category;

      const count = state.tapCounts.get(btnDef.id) || 0;
      const countSpan = document.createElement("span");
      countSpan.className = "btn-tap-count";
      countSpan.textContent = count > 0 ? `${count} tapped` : "Ready";

      topRow.append(categorySpan, countSpan);

      const labelSpan = document.createElement("span");
      labelSpan.className = "btn-label";
      labelSpan.textContent = btnDef.label;

      button.append(topRow, labelSpan);

      if (btnDef.description) {
        const descSpan = document.createElement("span");
        descSpan.className = "btn-description";
        descSpan.textContent = btnDef.description;
        button.appendChild(descSpan);
      }

      button.addEventListener("click", () => handleButtonTap(btnDef, button, countSpan));
      els.buttonGrid.appendChild(button);
    });
  }

  function renderTapLogs() {
    els.tapLogList.innerHTML = "";

    if (state.logs.length === 0) {
      const empty = document.createElement("li");
      empty.className = "empty-log";
      empty.textContent = "Tap any button to send its label and timestamp to the API.";
      els.tapLogList.appendChild(empty);
      return;
    }

    state.logs.forEach((entry) => {
      const li = document.createElement("li");
      li.className = entry.ok ? "tap-log-item" : "tap-log-item is-error";

      const top = document.createElement("div");
      top.className = "tap-log-top";

      const labelEl = document.createElement("span");
      labelEl.className = "tap-log-label";
      labelEl.textContent = entry.label;

      const statusEl = document.createElement("span");
      statusEl.className = "tap-log-status";
      statusEl.textContent = entry.statusText;

      top.append(labelEl, statusEl);

      const timeEl = document.createElement("div");
      timeEl.className = "tap-log-time";
      timeEl.textContent = entry.timestamp;

      li.append(top, timeEl);
      els.tapLogList.appendChild(li);
    });
  }

  function updateLastResponseCard(ok, statusText, payload, responseBody) {
    els.lastResponseCard.hidden = false;
    els.lastStatusBadge.className = ok ? "badge-ok" : "badge-err";
    els.lastStatusBadge.textContent = statusText;
    els.lastTapTime.textContent = new Date(payload.timestamp).toLocaleTimeString();
    els.lastPayloadPreview.textContent = JSON.stringify(
      { sent: payload, response: responseBody },
      null,
      2
    );
  }

  async function handleButtonTap(btnDef, buttonEl, countSpan) {
    const targetUrl = buildTargetUrl();
    const timestamp = new Date().toISOString();
    const payload = {
      timestamp,
      label: btnDef.label
    };

    buttonEl.disabled = true;
    buttonEl.classList.add("is-tapping");
    showError("");

    try {
      const response = await fetch(targetUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json"
        },
        body: JSON.stringify(payload)
      });

      const responseText = await response.text();
      let parsedResponse = responseText;
      try {
        parsedResponse = responseText ? JSON.parse(responseText) : null;
      } catch {
        // Keep plain text response if endpoint returns non-JSON
      }

      if (!response.ok) {
        const msg = parsedResponse?.message || `${response.status} ${response.statusText}`;
        throw new Error(`POST ${targetUrl} failed: ${msg}`);
      }
      unwrapErrorResponse(parsedResponse);

      const nextCount = (state.tapCounts.get(btnDef.id) || 0) + 1;
      state.tapCounts.set(btnDef.id, nextCount);
      countSpan.textContent = `${nextCount} tapped`;

      const statusText = `${response.status} ${response.statusText || "OK"}`.trim();
      state.logs.unshift({
        ok: true,
        label: payload.label,
        timestamp: payload.timestamp,
        statusText
      });

      updateLastResponseCard(true, statusText, payload, parsedResponse);
      renderTapLogs();
      setStatus("ready", `Posted "${btnDef.label}"`);
    } catch (error) {
      const message = error instanceof Error ? error.message : "Failed to post button tap.";
      showError(message);
      state.logs.unshift({
        ok: false,
        label: payload.label,
        timestamp: payload.timestamp,
        statusText: "Failed"
      });
      updateLastResponseCard(false, "POST Error", payload, { error: message });
      renderTapLogs();
      setStatus("error", "POST failed");
    } finally {
      buttonEl.disabled = false;
      buttonEl.classList.remove("is-tapping");
    }
  }

  async function loadButtons() {
    const targetUrl = buildTargetUrl();
    els.activeEndpointLabel.textContent = targetUrl;

    if (needsSheetId(targetUrl)) {
      state.buttons = [];
      els.buttonGrid.innerHTML = "";
      els.buttonCountLabel.textContent = "(0 buttons)";
      els.configPanel.hidden = false;
      els.toggleConfigBtn.setAttribute("aria-expanded", "true");
      showError("Enter your Sheet ID above (for ?id=...) and click Apply & Reload.");
      setStatus("loading", "Needs Sheet ID");
      return;
    }

    setStatus("loading", "Loading buttons…");
    showError("");
    renderLoadingSkeletons();

    try {
      const response = await fetch(targetUrl, {
        method: "GET",
        headers: {
          Accept: "application/json"
        }
      });

      const responseText = await response.text();
      let data;
      try {
        data = responseText ? JSON.parse(responseText) : null;
      } catch {
        throw new Error(`GET ${targetUrl} did not return valid JSON.`);
      }

      if (!response.ok) {
        const msg = data?.message || `${response.status} ${response.statusText}`;
        throw new Error(`GET ${targetUrl} failed: ${msg}`);
      }

      state.buttons = normalizeButtons(data);
      renderButtons();
      setStatus("ready", `Loaded ${state.buttons.length} buttons`);
    } catch (error) {
      state.buttons = [];
      els.buttonGrid.innerHTML = "";
      els.buttonCountLabel.textContent = "(0 buttons)";
      const message = error instanceof Error ? error.message : "Unable to load button definitions.";
      showError(message);
      setStatus("error", "Load failed");
    }
  }

  els.reloadBtn.addEventListener("click", () => {
    loadButtons();
  });

  els.toggleConfigBtn.addEventListener("click", () => {
    const isHidden = els.configPanel.hidden;
    els.configPanel.hidden = !isHidden;
    els.toggleConfigBtn.setAttribute("aria-expanded", String(isHidden));
  });

  els.configForm.addEventListener("submit", (event) => {
    event.preventDefault();
    const nextUrl = els.apiUrlInput.value.trim();
    if (!nextUrl) return;
    state.apiUrl = nextUrl;
    state.sheetId = els.sheetIdInput.value.trim();
    localStorage.setItem(STORAGE_KEY_URL, state.apiUrl);
    localStorage.setItem(STORAGE_KEY_ID, state.sheetId);
    loadButtons();
  });

  els.resetApiBtn.addEventListener("click", () => {
    state.apiUrl = DEFAULT_API_URL;
    state.sheetId = "";
    els.apiUrlInput.value = DEFAULT_API_URL;
    els.sheetIdInput.value = "";
    localStorage.setItem(STORAGE_KEY_URL, DEFAULT_API_URL);
    localStorage.removeItem(STORAGE_KEY_ID);
    loadButtons();
  });

  els.clearLogBtn.addEventListener("click", () => {
    state.logs = [];
    els.lastResponseCard.hidden = true;
    renderTapLogs();
  });

  loadButtons();
})();

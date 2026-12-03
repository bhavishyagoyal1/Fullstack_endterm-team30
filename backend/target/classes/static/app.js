/* Munim AI — dependency-free dashboard */
(() => {
  "use strict";

  const TOKEN_KEY = "munimai.token";
  const USER_KEY = "munimai.user";

  const state = {
    token: localStorage.getItem(TOKEN_KEY) || "",
    user: safeJson(localStorage.getItem(USER_KEY)),
    dashboard: null,
    contacts: [],
    confirmations: [],
    auditMessages: [],
    lastWebhookPayload: null,
    lastWebhookBody: "",
    activeTab: "overview"
  };

  const $ = (selector, root = document) => root.querySelector(selector);
  const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

  const TAB_META = {
    overview: ["Today's khata", "Overview"],
    contacts: ["Khata book", "Contacts & balances"],
    confirmations: ["Human in the loop", "Pending confirmations"],
    audit: ["Trace every step", "Audit trail"],
    lab: ["Adapter playground", "Webhook Lab"]
  };

  const STATUS_CLASS = {
    POSTED: "pill-posted",
    PENDING_CONFIRMATION: "pill-pending",
    QUERY_ANSWERED: "pill-query",
    DUPLICATE: "pill-duplicate",
    REJECTED: "pill-rejected",
    FAILED: "pill-failed",
    RECEIVED: "pill-duplicate",
    TRANSCRIBED: "pill-query"
  };

  /* ------------------------------ boot ------------------------------ */

  document.addEventListener("DOMContentLoaded", init);

  async function init() {
    wireEvents();
    if (state.token) {
      try {
        const me = await api("/api/auth/me");
        state.user = me;
        localStorage.setItem(USER_KEY, JSON.stringify(me));
        enterApp();
        return;
      } catch (error) {
        clearSession();
      }
    }
    showLogin();
  }

  function wireEvents() {
    $("#loginForm").addEventListener("submit", handleLogin);
    $("#logoutBtn").addEventListener("click", () => {
      clearSession();
      showLogin();
      toast("Signed out");
    });
    $("#refreshBtn").addEventListener("click", () => loadAll(true));
    $("#auditRefreshBtn").addEventListener("click", () => loadAudit(true));

    $$(".nav-item").forEach((button) => {
      button.addEventListener("click", () => switchTab(button.dataset.tab));
    });

    document.addEventListener("click", (event) => {
      const jump = event.target.closest("[data-tab-jump]");
      if (jump) {
        switchTab(jump.dataset.tabJump);
      }
      const recipe = event.target.closest("[data-recipe]");
      if (recipe) {
        applyRecipe(recipe.dataset.recipe);
      }
      const contactRow = event.target.closest("[data-contact-id]");
      if (contactRow) {
        openContactLedger(Number(contactRow.dataset.contactId));
      }
      const auditRow = event.target.closest("[data-audit-id]");
      if (auditRow) {
        openAuditDetail(Number(auditRow.dataset.auditId));
      }
      const confirmButton = event.target.closest("[data-confirm-token]");
      if (confirmButton) {
        confirmPending(confirmButton.dataset.confirmToken);
      }
      const rejectButton = event.target.closest("[data-reject-token]");
      if (rejectButton) {
        rejectPending(rejectButton.dataset.rejectToken);
      }
      const candidate = event.target.closest("[data-candidate-id]");
      if (candidate) {
        const card = candidate.closest(".confirmation-card");
        if (card) {
          const select = $(".confirm-contact", card);
          if (select) {
            select.value = candidate.dataset.candidateId;
          }
        }
      }
      const reverseButton = event.target.closest("[data-reverse-entry]");
      if (reverseButton) {
        reverseEntry(Number(reverseButton.dataset.reverseEntry));
      }
      if (event.target.matches("[data-close-modal]")) {
        closeModal();
      }
    });

    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape") {
        closeModal();
      }
    });

    $("#contactSearch").addEventListener("input", renderContacts);

    $("#whType").addEventListener("change", () => {
      const audio = $("#whType").value === "audio";
      $("#whTextLabel").hidden = audio;
      $("#whTranscriptLabel").hidden = !audio;
    });

    $("#webhookForm").addEventListener("submit", sendWebhook);
    $("#replayBtn").addEventListener("click", replayWebhook);
  }

  /* ------------------------------ auth ------------------------------ */

  async function handleLogin(event) {
    event.preventDefault();
    const errorBox = $("#loginError");
    errorBox.hidden = true;
    try {
      const response = await api("/api/auth/login", {
        method: "POST",
        body: {
          username: $("#loginUsername").value.trim(),
          password: $("#loginPassword").value
        },
        anonymous: true
      });
      state.token = response.token;
      state.user = response.user;
      localStorage.setItem(TOKEN_KEY, response.token);
      localStorage.setItem(USER_KEY, JSON.stringify(response.user));
      enterApp();
      toast("Welcome back, " + (response.user.displayName || response.user.username));
    } catch (error) {
      errorBox.textContent = error.message || "Unable to sign in";
      errorBox.hidden = false;
    }
  }

  function enterApp() {
    $("#loginView").hidden = true;
    $("#appView").hidden = false;
    const name = state.user?.displayName || state.user?.username || "Shop Owner";
    $("#userName").textContent = name;
    $("#userRole").textContent = (state.user?.role || "OWNER").toUpperCase();
    $("#userInitial").textContent = name.trim().charAt(0).toUpperCase() || "S";
    switchTab("overview");
    loadAll();
  }

  function showLogin() {
    $("#appView").hidden = true;
    $("#loginView").hidden = false;
    $("#loginPassword").value = "";
  }

  function clearSession() {
    state.token = "";
    state.user = null;
    state.dashboard = null;
    state.contacts = [];
    state.confirmations = [];
    state.auditMessages = [];
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
  }

  /* ------------------------------ api ------------------------------ */

  async function api(path, options = {}) {
    const headers = { Accept: "application/json" };
    if (!options.anonymous && state.token) {
      headers.Authorization = "Bearer " + state.token;
    }
    let body;
    if (options.body !== undefined) {
      headers["Content-Type"] = "application/json";
      body = typeof options.body === "string" ? options.body : JSON.stringify(options.body);
    }

    let response;
    try {
      response = await fetch(path, {
        method: options.method || (body ? "POST" : "GET"),
        headers,
        body
      });
    } catch (networkError) {
      throw new Error("Cannot reach the API. Is the backend running on port 8080?");
    }

    const text = await response.text();
    let payload = null;
    if (text) {
      try {
        payload = JSON.parse(text);
      } catch (parseError) {
        payload = { message: text };
      }
    }

    if (!response.ok) {
      const error = new Error(payload?.message || payload?.error || "Request failed (" + response.status + ")");
      error.status = response.status;
      error.payload = payload;
      if (response.status === 401 && !options.anonymous) {
        clearSession();
        showLogin();
      }
      throw error;
    }
    return payload;
  }

  /* ------------------------------ loading ------------------------------ */

  async function loadAll(showToast = false) {
    if (!state.token) {
      return;
    }
    try {
      const [dashboard, contacts, confirmations, auditMessages] = await Promise.all([
        api("/api/dashboard"),
        api("/api/contacts"),
        api("/api/confirmations?status=PENDING"),
        api("/api/audit/messages")
      ]);
      state.dashboard = dashboard;
      state.contacts = contacts || [];
      state.confirmations = confirmations || [];
      state.auditMessages = auditMessages || [];
      renderAll();
      if (showToast) {
        toast("Dashboard refreshed");
      }
    } catch (error) {
      handleError(error);
    }
  }

  async function loadAudit(showToast = false) {
    try {
      state.auditMessages = await api("/api/audit/messages");
      renderAudit();
      if (showToast) {
        toast("Audit trail reloaded");
      }
    } catch (error) {
      handleError(error);
    }
  }

  function renderAll() {
    renderStats();
    renderOverview();
    renderContacts();
    renderConfirmations();
    renderAudit();
    renderBadge();
  }

  function renderBadge() {
    const badge = $("#confirmBadge");
    const count = state.confirmations.length;
    badge.textContent = String(count);
    badge.hidden = count === 0;
  }

  /* ------------------------------ overview ------------------------------ */

  function renderStats() {
    const summary = state.dashboard?.summary || {};
    $("#statReceivable").textContent = money(summary.totalReceivable || 0);
    $("#statPayable").textContent = money(summary.totalPayable || 0);
    $("#statContacts").textContent = String(state.dashboard?.contactCount ?? state.contacts.length);
    $("#statPending").textContent = String(state.dashboard?.pendingConfirmationCount ?? state.confirmations.length);
  }

  function renderOverview() {
    const contacts = (state.dashboard?.contacts || state.contacts || []).slice(0, 5);
    const contactBox = $("#overviewContacts");
    if (!contacts.length) {
      contactBox.className = "contact-mini-list empty-state";
      contactBox.textContent = "No contacts yet. Seed data should appear after startup.";
    } else {
      contactBox.className = "contact-mini-list";
      contactBox.innerHTML = contacts.map((contact) => `
        <div class="mini-row" data-contact-id="${contact.id}" role="button" tabindex="0">
          <span class="person-avatar">${esc(initials(contact.name))}</span>
          <div class="grow">
            <strong>${esc(contact.name)}</strong>
            <small>${esc(contact.balanceMeaning || "")}</small>
          </div>
          <span class="mini-amount ${balanceClass(contact.balance)}">${money(contact.balance || 0)}</span>
        </div>
      `).join("");
    }

    const pending = (state.confirmations || []).slice(0, 3);
    const pendingBox = $("#overviewPending");
    if (!pending.length) {
      pendingBox.className = "pending-mini-list empty-state";
      pendingBox.textContent = "Nothing waiting. Sab clear hai.";
    } else {
      pendingBox.className = "pending-mini-list";
      pendingBox.innerHTML = pending.map((item) => `
        <div class="pending-mini">
          <strong>${esc(item.proposedContactName || "Unknown contact")} · ${money(item.proposedAmount || 0)}</strong>
          <span>${esc(item.transcript || item.reason || "")}</span>
        </div>
      `).join("");
    }

    const entries = state.dashboard?.recentEntries || [];
    const ledgerBox = $("#overviewLedger");
    if (!entries.length) {
      ledgerBox.className = "table-wrap empty-state";
      ledgerBox.textContent = "No ledger entries yet. Send a voice note in Webhook Lab.";
    } else {
      ledgerBox.className = "table-wrap";
      ledgerBox.innerHTML = ledgerTable(entries, { showContact: true, actions: false });
    }
  }

  /* ------------------------------ contacts ------------------------------ */

  function renderContacts() {
    const query = ($("#contactSearch").value || "").trim().toLowerCase();
    const contacts = state.contacts.filter((contact) => {
      if (!query) {
        return true;
      }
      return (contact.name || "").toLowerCase().includes(query)
        || (contact.phoneNumber || "").toLowerCase().includes(query);
    });

    const box = $("#contactsTable");
    if (!contacts.length) {
      box.className = "table-wrap empty-state";
      box.textContent = query ? "No contact matches that search." : "No contacts yet.";
      return;
    }
    box.className = "table-wrap";
    box.innerHTML = `
      <table>
        <thead>
          <tr>
            <th>Contact</th>
            <th>Phone</th>
            <th class="num">Balance</th>
            <th>Meaning</th>
            <th>Last entry</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          ${contacts.map((contact) => `
            <tr>
              <td>
                <span class="person">
                  <span class="person-avatar">${esc(initials(contact.name))}</span>
                  ${esc(contact.name)}
                </span>
              </td>
              <td>${esc(contact.phoneNumber || "—")}</td>
              <td class="num ${balanceClass(contact.balance)}">${money(contact.balance || 0)}</td>
              <td><span class="pill ${contact.balance > 0 ? "pill-debit" : contact.balance < 0 ? "pill-credit" : "pill-posted"}">${esc(contact.balanceMeaning || "")}</span></td>
              <td>${dateTime(contact.lastEntryAt)}</td>
              <td><button class="link-btn" data-contact-id="${contact.id}">Open khata</button></td>
            </tr>
          `).join("")}
        </tbody>
      </table>
    `;
  }

  async function openContactLedger(contactId) {
    try {
      const ledger = await api("/api/contacts/" + contactId + "/ledger");
      const contact = ledger.contact || {};
      const entries = ledger.entries || [];
      openModal(`
        <div class="modal-head">
          <div>
            <p class="eyebrow">Khata ledger</p>
            <h3>${esc(contact.name || "Contact")}</h3>
            <p class="muted small">${esc(contact.phoneNumber || "No phone on file")}</p>
          </div>
          <button class="modal-close" data-close-modal aria-label="Close">×</button>
        </div>
        <div class="ledger-summary">
          <div class="mini-stat">
            <span>Balance</span>
            <strong class="${balanceClass(ledger.balance)}">${money(ledger.balance || 0)}</strong>
          </div>
          <div class="mini-stat">
            <span>Meaning</span>
            <strong>${esc(ledger.balanceMeaning || "")}</strong>
          </div>
          <div class="mini-stat">
            <span>Entries</span>
            <strong>${entries.length}</strong>
          </div>
        </div>
        <div class="${entries.length ? "table-wrap" : "table-wrap empty-state"}">
          ${entries.length ? ledgerTable(entries, { showContact: false, actions: true }) : "No ledger entries for this contact yet."}
        </div>
        <p class="muted small" style="margin-top:14px">Reversing an entry appends a compensating row. The original stays visible for the audit trail.</p>
      `);
    } catch (error) {
      handleError(error);
    }
  }

  function ledgerTable(entries, options) {
    return `
      <table>
        <thead>
          <tr>
            <th>Date</th>
            ${options.showContact ? "<th>Contact</th>" : ""}
            <th>Type</th>
            <th>Direction</th>
            <th class="num">Amount</th>
            <th>Category</th>
            <th>Status</th>
            <th>Narration</th>
            ${options.actions ? "<th></th>" : ""}
          </tr>
        </thead>
        <tbody>
          ${entries.map((entry) => `
            <tr>
              <td>${dateTime(entry.occurredAt)}</td>
              ${options.showContact ? `<td>${esc(entry.contactName || "—")}</td>` : ""}
              <td><span class="pill ${entry.entryType === "REVERSAL" ? "pill-reversed" : "pill-posted"}">${esc(entry.entryType || "")}</span></td>
              <td><span class="pill ${entry.direction === "DEBIT" ? "pill-debit" : "pill-credit"}">${esc(entry.direction || "")}</span></td>
              <td class="num ${entry.direction === "DEBIT" ? "balance-positive" : "balance-negative"}">${money(entry.amount || 0)}</td>
              <td>${esc(entry.category || "—")}</td>
              <td><span class="pill ${entry.status === "REVERSED" ? "pill-reversed" : "pill-posted"}">${esc(entry.status || "")}</span></td>
              <td class="small">${esc(entry.narration || "")}${entry.reversesEntryId ? " · reverses #" + entry.reversesEntryId : ""}</td>
              ${options.actions ? `<td>${entry.entryType === "ORIGINAL" && entry.status === "POSTED" ? `<button class="btn btn-ghost btn-small" data-reverse-entry="${entry.id}">Reverse</button>` : ""}</td>` : ""}
            </tr>
          `).join("")}
        </tbody>
      </table>
    `;
  }

  async function reverseEntry(entryId) {
    const reason = window.prompt("Reason for reversing ledger entry #" + entryId + "?", "Demo reversal — posted in error");
    if (reason === null) {
      return;
    }
    try {
      const result = await api("/api/ledger/" + entryId + "/reverse", {
        method: "POST",
        body: { reason: reason.trim() || "Manual undo" }
      });
      closeModal();
      toast("Entry #" + entryId + " reversed with compensating entry #" + result.compensatingEntry.id);
      await loadAll();
    } catch (error) {
      handleError(error);
    }
  }

  /* ------------------------------ confirmations ------------------------------ */

  function renderConfirmations() {
    const box = $("#confirmationList");
    if (!state.confirmations.length) {
      box.className = "confirmation-list empty-state";
      box.textContent = "Nothing waiting for confirmation. Ambiguous names and amounts will appear here.";
      return;
    }
    box.className = "confirmation-list";
    box.innerHTML = state.confirmations.map((item) => {
      const candidates = item.contactCandidates || [];
      const allContacts = state.contacts || [];
      const options = [
        `<option value="">— Choose contact —</option>`,
        ...candidates.map((candidate) => `<option value="${candidate.id}" ${item.proposedContactId === candidate.id ? "selected" : ""}>${esc(candidate.name)} (match)</option>`),
        ...allContacts.filter((contact) => !candidates.some((candidate) => candidate.id === contact.id))
          .map((contact) => `<option value="${contact.id}" ${item.proposedContactId === contact.id ? "selected" : ""}>${esc(contact.name)}</option>`)
      ].join("");
      return `
        <article class="confirmation-card">
          <div class="confirmation-top">
            <div>
              <p class="eyebrow">Message #${item.inboundMessageId} · ${esc(item.senderId || "unknown sender")}</p>
              <strong>${esc(item.proposedContactName || "Contact needs a decision")}</strong>
            </div>
            <span class="pill pill-pending">${esc(item.status)}</span>
          </div>
          <div class="transcript-quote">“${esc(item.transcript || "No transcript stored")}”</div>
          <div class="reason-box">${esc(item.reason || "Confirmation required")}</div>
          ${candidates.length ? `<div class="candidate-list">${candidates.map((candidate) => `<button class="candidate" data-candidate-id="${candidate.id}" type="button">${esc(candidate.name)}</button>`).join("")}</div>` : ""}
          <div class="confirm-grid">
            <label>Contact
              <select class="confirm-contact">${options}</select>
            </label>
            <label>Amount (₹)
              <input class="confirm-amount" type="number" min="0.01" step="0.01" value="${item.proposedAmount ?? ""}">
            </label>
            <label>Direction
              <select class="confirm-direction">
                <option value="DEBIT" ${item.proposedDirection === "DEBIT" ? "selected" : ""}>DEBIT — shop gave</option>
                <option value="CREDIT" ${item.proposedDirection === "CREDIT" ? "selected" : ""}>CREDIT — shop received</option>
              </select>
            </label>
            <label>Category
              <input class="confirm-category" value="${esc(item.proposedCategory || "")}">
            </label>
          </div>
          <label style="margin-top:10px">Note
            <input class="confirm-note" value="${esc(item.note || "")}">
          </label>
          <div class="confirm-actions">
            <button class="btn btn-primary btn-small" type="button" data-confirm-token="${esc(item.token)}">Confirm & post</button>
            <button class="btn btn-ghost btn-small" type="button" data-reject-token="${esc(item.token)}">Reject</button>
            <span class="muted small">Created ${dateTime(item.createdAt)} · expires ${dateTime(item.expiresAt)}</span>
          </div>
        </article>
      `;
    }).join("");
  }

  async function confirmPending(token) {
    const card = document.querySelector('[data-confirm-token="' + cssEscape(token) + '"]')?.closest(".confirmation-card");
    if (!card) {
      return;
    }
    const contactId = $(".confirm-contact", card).value;
    const amount = $(".confirm-amount", card).value;
    const direction = $(".confirm-direction", card).value;
    const category = $(".confirm-category", card).value.trim();
    const note = $(".confirm-note", card).value.trim();
    try {
      const result = await api("/api/confirmations/" + encodeURIComponent(token) + "/confirm", {
        method: "POST",
        body: {
          contactId: contactId ? Number(contactId) : null,
          amount: amount ? Number(amount) : null,
          direction,
          category: category || null,
          note: note || null
        }
      });
      toast("Posted ledger entry #" + result.ledgerEntry.id + " for " + result.ledgerEntry.contactName);
      await loadAll();
    } catch (error) {
      handleError(error);
    }
  }

  async function rejectPending(token) {
    const reason = window.prompt("Why are you rejecting this entry?", "Rejected by shop owner");
    if (reason === null) {
      return;
    }
    try {
      await api("/api/confirmations/" + encodeURIComponent(token) + "/reject", {
        method: "POST",
        body: { reason: reason.trim() || "Rejected by shop owner" }
      });
      toast("Confirmation rejected; nothing was written to the ledger");
      await loadAll();
    } catch (error) {
      handleError(error);
    }
  }

  /* ------------------------------ audit ------------------------------ */

  function renderAudit() {
    const box = $("#auditList");
    if (!state.auditMessages.length) {
      box.className = "audit-list empty-state";
      box.textContent = "No inbound messages yet. Send one from Webhook Lab.";
      return;
    }
    box.className = "audit-list";
    box.innerHTML = state.auditMessages.map((message) => `
      <div class="audit-row" data-audit-id="${message.id}">
        <div>
          <strong>${esc(message.transcript || "(no transcript)")}</strong>
          <small>#${message.id} · ${esc(message.messageType)} · ${esc(message.senderId)} · ${dateTime(message.receivedAt)} · ${esc(message.externalId)}</small>
        </div>
        <div class="audit-side">
          ${message.confirmation ? `<span class="pill pill-${confirmationClass(message.confirmation.status)}">${esc(message.confirmation.status)}</span>` : ""}
          <span class="pill ${STATUS_CLASS[message.status] || "pill-duplicate"}">${esc(message.status)}</span>
        </div>
      </div>
    `).join("");
  }

  async function openAuditDetail(messageId) {
    try {
      const message = await api("/api/audit/messages/" + messageId);
      const events = message.events || [];
      const entries = message.ledgerEntries || [];
      const confirmation = message.confirmation;
      openModal(`
        <div class="modal-head">
          <div>
            <p class="eyebrow">Inbound message #${message.id}</p>
            <h3>${esc(message.status)} ${message.messageType === "AUDIO" ? "· audio" : "· text"}</h3>
            <p class="muted small">${esc(message.senderName || message.senderId)} · ${esc(message.provider)} · ${dateTime(message.receivedAt)}</p>
          </div>
          <button class="modal-close" data-close-modal aria-label="Close">×</button>
        </div>
        <div class="audit-detail-grid">
          <div class="detail-box">
            <strong>Transcript</strong>
            ${esc(message.transcript || "No transcript stored")}
            ${message.transcriptEngine ? `<div class="muted small" style="margin-top:6px">${esc(message.transcriptEngine)} · confidence ${Math.round((message.transcriptConfidence || 0) * 100)}%</div>` : ""}
          </div>
          <div class="detail-box">
            <strong>Confirmation</strong>
            ${confirmation ? `
              Status: <span class="pill pill-${confirmationClass(confirmation.status)}">${esc(confirmation.status)}</span><br>
              Reason: ${esc(confirmation.reason || "—")}<br>
              Resolved by: ${esc(confirmation.resolvedBy || "—")} ${confirmation.resolvedAt ? "at " + dateTime(confirmation.resolvedAt) : ""}<br>
              Resulting entry: ${confirmation.resultingEntryId ? "#" + confirmation.resultingEntryId : "—"}
            ` : "No confirmation was required."}
          </div>
        </div>
        ${message.replyText ? `<div class="detail-box" style="margin-bottom:12px"><strong>Reply sent</strong>${esc(message.replyText)}</div>` : ""}
        ${message.errorMessage ? `<div class="detail-box" style="margin-bottom:12px;color:#a54636"><strong>Error</strong>${esc(message.errorMessage)}</div>` : ""}
        <p class="eyebrow">Ledger entries</p>
        <div class="${entries.length ? "table-wrap" : "table-wrap empty-state"}" style="margin-bottom:16px">
          ${entries.length ? ledgerTable(entries, { showContact: true, actions: true }) : "No ledger entries linked to this message."}
        </div>
        <p class="eyebrow">Event trail</p>
        <div class="timeline">
          ${events.map((event) => `
            <div class="timeline-item">
              <div>
                <strong>${esc(event.action)}</strong>
                <small>${esc(event.actor)} · ${dateTime(event.createdAt)}</small>
                ${event.details ? `<pre>${esc(JSON.stringify(event.details, null, 2))}</pre>` : ""}
              </div>
            </div>
          `).join("") || '<p class="muted small">No audit events recorded.</p>'}
        </div>
      `);
    } catch (error) {
      handleError(error);
    }
  }

  /* ------------------------------ webhook lab ------------------------------ */

  const RECIPES = {
    auto: {
      type: "text",
      sender: "+919876543210",
      senderName: "Ramesh Kumar",
      text: "Ramesh Kumar ko 500 diye diesel ke liye"
    },
    amount: {
      type: "text",
      sender: "+919876543210",
      senderName: "Ramesh Kumar",
      text: "Ramesh Kumar ko 500 diye, diesel 1200 ka bill"
    },
    name: {
      type: "text",
      sender: "+919900000001",
      senderName: "Ramesh Stores",
      text: "Ramesh ko 250 liye"
    },
    audio: {
      type: "audio",
      sender: "+919812345678",
      senderName: "Sunita Devi",
      text: "",
      transcript: "Sunita Devi ne 750 diye"
    }
  };

  function applyRecipe(key) {
    const recipe = RECIPES[key];
    if (!recipe) {
      return;
    }
    $("#whType").value = recipe.type;
    $("#whSender").value = recipe.sender;
    $("#whSenderName").value = recipe.senderName;
    $("#whText").value = recipe.text || "";
    $("#whTranscript").value = recipe.transcript || "";
    $("#whMessageId").value = "demo-" + key + "-" + Date.now();
    $("#whType").dispatchEvent(new Event("change"));
    switchTab("lab");
    toast("Recipe loaded. Press “Send to webhook”.");
  }

  async function sendWebhook(event) {
    event.preventDefault();
    const type = $("#whType").value;
    const messageId = $("#whMessageId").value.trim() || "demo-" + Date.now();
    $("#whMessageId").value = messageId;
    const payload = {
      messageId,
      from: $("#whSender").value.trim(),
      senderName: $("#whSenderName").value.trim(),
      type,
      timestamp: new Date().toISOString()
    };
    if (type === "audio") {
      payload.audio = {
        id: "audio-" + messageId,
        transcript: $("#whTranscript").value.trim()
      };
      payload.transcript = $("#whTranscript").value.trim();
      payload.language = "hi";
    } else {
      payload.text = $("#whText").value.trim();
    }

    state.lastWebhookPayload = payload;
    state.lastWebhookBody = JSON.stringify(payload);
    await postWebhook(payload, false);
  }

  async function replayWebhook() {
    if (!state.lastWebhookPayload) {
      toast("Send a message first, then replay it.", "warn");
      return;
    }
    await postWebhook(state.lastWebhookPayload, true);
  }

  async function postWebhook(payload, replay) {
    const resultBox = $("#webhookResult");
    try {
      const response = await api("/api/webhooks/whatsapp", {
        method: "POST",
        body: JSON.stringify(payload),
        anonymous: true
      });
      resultBox.hidden = false;
      resultBox.textContent = JSON.stringify(response, null, 2);
      $("#replayBtn").disabled = false;

      const result = response?.results?.[0];
      if (!result) {
        toast("Webhook accepted but returned no result", "warn");
      } else if (result.duplicate) {
        toast("Duplicate ignored — original message #" + result.inboundMessageId + " already processed", "warn");
      } else if (result.confirmationToken) {
        toast("Needs confirmation: " + (result.reply || result.status), "warn");
      } else {
        toast((replay ? "Replay result: " : "") + result.status + (result.reply ? " — " + result.reply : ""));
      }
      await loadAll();
    } catch (error) {
      resultBox.hidden = false;
      resultBox.textContent = JSON.stringify(error.payload || { message: error.message }, null, 2);
      handleError(error);
    }
  }

  /* ------------------------------ navigation ------------------------------ */

  function switchTab(tab) {
    if (!TAB_META[tab]) {
      tab = "overview";
    }
    state.activeTab = tab;
    $$(".nav-item").forEach((button) => {
      button.classList.toggle("active", button.dataset.tab === tab);
    });
    $$(".tab-panel").forEach((panel) => {
      panel.classList.toggle("active", panel.id === "tab-" + tab);
    });
    const meta = TAB_META[tab];
    $("#tabEyebrow").textContent = meta[0];
    $("#tabTitle").textContent = meta[1];
  }

  /* ------------------------------ modal + toast ------------------------------ */

  function openModal(html) {
    const root = $("#modalRoot");
    root.innerHTML = `
      <div class="modal-backdrop" data-close-modal>
        <div class="modal" role="dialog" aria-modal="true">
          ${html}
        </div>
      </div>
    `;
    document.body.style.overflow = "hidden";
  }

  function closeModal() {
    $("#modalRoot").innerHTML = "";
    document.body.style.overflow = "";
  }

  function toast(message, kind) {
    const root = $("#toastRoot");
    const element = document.createElement("div");
    element.className = "toast" + (kind ? " " + kind : "");
    element.textContent = message;
    root.appendChild(element);
    window.setTimeout(() => element.remove(), 5200);
  }

  function handleError(error) {
    console.error(error);
    toast(error.message || "Something went wrong", "error");
  }

  /* ------------------------------ helpers ------------------------------ */

  function money(value) {
    const number = Number(value || 0);
    if (!Number.isFinite(number)) {
      return "₹0";
    }
    const formatted = Math.abs(number).toLocaleString("en-IN", { maximumFractionDigits: 2 });
    return (number < 0 ? "−₹" : "₹") + formatted;
  }

  function balanceClass(value) {
    const number = Number(value || 0);
    if (number > 0) {
      return "balance-positive";
    }
    if (number < 0) {
      return "balance-negative";
    }
    return "balance-zero";
  }

  function dateTime(value) {
    if (!value) {
      return "—";
    }
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
      return "—";
    }
    return date.toLocaleString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit"
    });
  }

  function initials(name) {
    return (name || "?").trim().split(/\s+/).slice(0, 2).map((part) => part.charAt(0).toUpperCase()).join("");
  }

  function confirmationClass(status) {
    switch (status) {
      case "CONFIRMED": return "posted";
      case "REJECTED": return "rejected";
      case "EXPIRED": return "reversed";
      default: return "pending";
    }
  }

  function esc(value) {
    return String(value ?? "")
      .replaceAll("&", "&amp;")
      .replaceAll("<", "&lt;")
      .replaceAll(">", "&gt;")
      .replaceAll('"', "&quot;")
      .replaceAll("'", "&#39;");
  }

  function cssEscape(value) {
    if (window.CSS && typeof window.CSS.escape === "function") {
      return window.CSS.escape(value);
    }
    return String(value).replace(/["\\]/g, "\\$&");
  }

  function safeJson(value) {
    try {
      return value ? JSON.parse(value) : null;
    } catch (error) {
      return null;
    }
  }
})();

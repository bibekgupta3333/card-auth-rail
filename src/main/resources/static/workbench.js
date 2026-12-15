"use strict";

const accountId = "SYN-ACCOUNT-001";
const cardId = "SYN-CARD-001";
const accountPath = "/api/v1/accounts/" + accountId;
const cardPath = "/api/v1/cards/" + cardId;
const authorizationPath = "/api/v1/authorizations";
const dollars = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" });
const clock = new Intl.DateTimeFormat("en-US", {
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
  timeZone: "UTC",
  timeZoneName: "short"
});

const merchants = {
  merchant_cloud: { code: "5734", category: "Software" },
  merchant_travel: { code: "4722", category: "Travel" },
  merchant_cafe: { code: "5812", category: "Restaurants" },
  merchant_casino: { code: "7995", category: "Gambling" }
};

const presets = {
  routine: { merchant: "merchant_cloud", amount: "85.00" },
  blocked: { merchant: "merchant_casino", amount: "30.00" },
  limit: { merchant: "merchant_travel", amount: "550.00" }
};

const labels = {
  APPROVED: "Approved",
  DECLINED: "Declined",
  CARD_FROZEN: "The card is frozen",
  ACCOUNT_SUSPENDED: "The account is suspended",
  MCC_BLOCKED: "The merchant category is blocked",
  MERCHANT_BLOCKED: "The merchant is blocked",
  COUNTRY_BLOCKED: "The country is outside this card’s policy",
  TRANSACTION_LIMIT: "The purchase exceeds the transaction limit",
  DAILY_LIMIT: "The purchase exceeds the daily limit",
  BUDGET_EXCEEDED: "The purchase exceeds the monthly budget",
  INSUFFICIENT_FUNDS: "The account has insufficient available funds",
  VELOCITY_EXCEEDED: "The recent request limit was exceeded",
  FRAUD_SUSPECTED: "The fraud score reached the policy threshold",
  SYSTEM_UNAVAILABLE: "The service could not safely reserve funds"
};

const state = {
  card: null,
  decision: null,
  transactions: [],
  lifecycleAvailable: false,
  busy: false,
  submitted: new Map(),
  pendingOperations: new Map()
};

const get = id => document.getElementById(id);

function title(value) {
  return String(value ?? "")
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replaceAll("_", " ")
    .toLowerCase()
    .replace(/^./, first => first.toUpperCase());
}

function formatMoney(amount) {
  return Number.isSafeInteger(amount) ? dollars.format(amount / 100) : "—";
}

function minorUnits(value) {
  const match = /^(\d+)(?:\.(\d{1,2}))?$/.exec(value.trim());
  if (!match) throw new Error("Enter a positive amount with up to two decimal places.");
  const amount = Number(match[1]) * 100 + Number((match[2] ?? "").padEnd(2, "0"));
  if (!Number.isSafeInteger(amount) || amount <= 0) {
    throw new Error("Enter a valid positive amount.");
  }
  return amount;
}

function makeId(prefix) {
  const bytes = crypto.getRandomValues(new Uint8Array(8));
  const suffix = Array.from(bytes, byte => byte.toString(16).padStart(2, "0")).join("");
  return prefix + "_" + suffix;
}

function newAuthorizationId() {
  get("request-id").value = makeId("auth");
}

function renderMerchantCategory() {
  const merchant = merchants[get("merchant").value];
  get("merchant-category").textContent = merchant.category + " · MCC " + merchant.code;
}

function setMessage(id, message, tone = "info") {
  const element = get(id);
  element.textContent = message;
  element.dataset.tone = tone;
  element.hidden = !message;
  if (message) get("announcement").textContent = message;
}

async function request(path, body) {
  let response;
  try {
    response = await fetch(path, body === undefined ? undefined : {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body)
    });
  } catch {
    throw new Error("Could not reach the simulator. Try again once it is available.");
  }

  const payload = await response.json().catch(() => null);
  if (!response.ok) {
    const detail = payload?.detail || payload?.message;
    if (detail) throw new Error(detail);
    if (response.status === 409) throw new Error("This ID is already in use or the authorization is in a different state.");
    if (response.status === 404) throw new Error("The simulator could not find this resource.");
    throw new Error("The simulator returned HTTP " + response.status + ".");
  }
  if (payload === null) throw new Error("The simulator returned an unreadable response.");
  return payload;
}

function renderBalance(balance) {
  get("available-amount").textContent = formatMoney(balance.availableBalanceMinor);
  get("posted-amount").textContent = formatMoney(balance.postedBalanceMinor);
  get("reserved-amount").textContent = formatMoney(balance.reservedAmountMinor);
}

function renderCard(card) {
  state.card = card;
  const status = card.status;
  get("card-status").dataset.status = status;
  get("card-status").textContent = title(status);
  get("freeze").textContent = status === "FROZEN" ? "Unfreeze card" : "Freeze card";
  get("freeze").disabled = state.busy || !["ACTIVE", "FROZEN"].includes(status);
  const policy = card.policy;
  get("policy-summary").textContent = policy
    ? formatMoney(policy.transactionLimitMinor) + " per purchase · " + formatMoney(policy.dailyLimitMinor) + " daily cap"
    : "Spending policy unavailable";
}

function renderAudit(events) {
  const list = get("audit-list");
  list.replaceChildren();
  get("audit-empty").hidden = events.length > 0;
  for (const event of [...events].reverse()) {
    const row = document.createElement("li");
    const eventName = document.createElement("strong");
    eventName.textContent = title(event.eventType);
    const reference = document.createElement("span");
    reference.className = "audit-reference";
    if (event.eventType.startsWith("AUTHORIZATION_") && event.referenceId) {
      const button = document.createElement("button");
      button.type = "button";
      button.textContent = event.referenceId;
      button.addEventListener("click", () => openDecision(event.referenceId));
      reference.append(button);
    } else {
      reference.textContent = event.referenceId ?? "";
    }
    const time = document.createElement("time");
    const eventTime = new Date(event.timestamp);
    if (!Number.isNaN(eventTime.getTime())) {
      time.dateTime = eventTime.toISOString();
      time.textContent = clock.format(eventTime);
    }
    row.append(eventName, reference, time);
    list.append(row);
  }
}

function renderLedger(entries) {
  const rows = get("ledger-rows");
  rows.replaceChildren();
  get("ledger-empty").hidden = entries.length > 0;
  get("ledger-table").hidden = entries.length === 0;
  for (const entry of entries) {
    const row = document.createElement("tr");
    const amounts = [entry.debitMinor, entry.creditMinor];
    const fields = [entry.operationId, title(entry.account), ...amounts.map(amount => amount ? formatMoney(amount) : "—")];
    for (const field of fields) {
      const cell = document.createElement("td");
      cell.textContent = field;
      row.append(cell);
    }
    rows.append(row);
  }
}

async function refreshAccount() {
  const results = await Promise.allSettled([
    request(accountPath + "/balance").then(renderBalance),
    request(cardPath).then(renderCard),
    request(accountPath + "/transactions").then(transactions => {
      state.transactions = transactions;
      state.lifecycleAvailable = true;
    }),
    request(accountPath + "/audit").then(renderAudit),
    request(accountPath + "/ledger").then(renderLedger)
  ]);
  const [balance, card, transactions] = results;
  if (card.status === "rejected" && !state.card) {
    get("card-status").dataset.status = "OFFLINE";
    get("card-status").textContent = "Unavailable";
  }
  if (transactions.status === "rejected") state.lifecycleAvailable = false;
  const failure = results.find(result => result.status === "rejected");
  if (failure) {
    const prefix = balance.status === "rejected" ? "Balance unavailable. " : "Some account details could not refresh. ";
    setMessage("connection-message", prefix + failure.reason.message, "error");
  } else {
    setMessage("connection-message", "");
  }
  renderLifecycle();
}

function renderDecision(decision) {
  state.decision = decision;
  get("trace-empty").hidden = true;
  get("trace-result").hidden = false;
  get("receipt").dataset.decision = decision.decision;
  get("trace-indicator").dataset.decision = decision.decision;
  get("decision-id").textContent = decision.authorizationId;
  get("decision-status").textContent = labels[decision.decision] ?? title(decision.decision);
  get("decision-reason").textContent = decision.decision === "APPROVED"
    ? "Policy checks passed"
    : labels[decision.reasonCode] ?? title(decision.reasonCode);
  get("decision-amount").textContent = formatMoney(decision.reservedAmountMinor);
  get("decision-time").textContent = Number.isFinite(decision.processingTimeMs) ? decision.processingTimeMs + " ms engine time" : "";

  const rules = get("rules");
  rules.replaceChildren();
  for (const result of decision.rules ?? []) {
    const row = document.createElement("li");
    const name = document.createElement("span");
    name.textContent = title(result.rule);
    const value = document.createElement("span");
    value.className = "rule-result";
    value.dataset.passed = String(result.passed);
    value.textContent = result.passed ? "Pass" : "Decline";
    row.append(name, value);
    rules.append(row);
  }

  const signals = get("fraud-signals");
  signals.replaceChildren();
  get("fraud-detail").hidden = !Number.isFinite(decision.fraudScore);
  get("fraud-score").textContent = decision.fraudScore + "/100";
  for (const signal of decision.fraudSignals ?? []) {
    const row = document.createElement("li");
    row.textContent = title(signal.signal) + " +" + signal.score;
    signals.append(row);
  }
  if (!signals.children.length) {
    const empty = document.createElement("li");
    empty.textContent = "No scored signals";
    signals.append(empty);
  }
  renderLifecycle();
}

function renderLifecycle() {
  const decision = state.decision;
  if (!decision) return;

  const operations = state.transactions.filter(operation => operation.authorizationId === decision.authorizationId);
  const clear = operations.find(operation => operation.type === "CLEARED");
  const reversal = operations.find(operation => operation.type === "REVERSED");
  const refunded = operations
    .filter(operation => operation.type === "REFUNDED")
    .reduce((total, operation) => total + operation.amountMinor, 0);

  const remaining = clear ? clear.amountMinor - refunded : 0;
  const approved = decision.decision === "APPROVED";
  get("lifecycle-actions").hidden = !state.lifecycleAvailable || !approved || Boolean(clear || reversal);
  get("refund-form").hidden = !state.lifecycleAvailable || remaining <= 0;
  if (remaining > 0) {
    get("refund").placeholder = "Up to " + formatMoney(remaining);
  }
  get("lifecycle-status").textContent = lifecycleLabel(approved, clear, reversal, remaining, refunded);
}

function lifecycleLabel(approved, clear, reversal, remaining, refunded) {
  if (!approved) return "No hold created";
  if (!state.lifecycleAvailable) return "History unavailable";
  if (reversal) return "Reversed";
  if (!clear) return "Hold active";
  if (remaining <= 0) return "Fully refunded";
  if (refunded) return formatMoney(refunded) + " refunded";
  return "Cleared";
}

function setBusy(busy) {
  state.busy = busy;
  const controls = "#authorization-form :is(input, select, button), #refund-form :is(input, button), .preset-button, #clear, #reverse";
  for (const control of document.querySelectorAll(controls)) {
    control.disabled = busy;
  }
  get("freeze").disabled = busy || !["ACTIVE", "FROZEN"].includes(state.card?.status);
}

async function runAction(messageId, action) {
  if (state.busy) return;
  setBusy(true);
  setMessage(messageId, "");
  try {
    await action();
  } catch (error) {
    setMessage(messageId, error.message, "error");
  } finally {
    setBusy(false);
  }
}

function authorizationInput() {
  const merchantId = get("merchant").value;
  return {
    authorizationId: get("request-id").value.trim(),
    cardId,
    merchantId,
    merchantCategoryCode: merchants[merchantId].code,
    amountMinor: minorUnits(get("amount").value),
    currency: "USD",
    country: get("country").value
  };
}

async function authorize(event) {
  event.preventDefault();
  await runAction("request-message", async () => {
    const payload = authorizationInput();
    const fingerprint = JSON.stringify(payload);
    const replay = state.submitted.get(payload.authorizationId) === fingerprint;
    const decision = await request(authorizationPath, payload);
    state.submitted.set(payload.authorizationId, fingerprint);
    setMessage("lifecycle-message", "");
    renderDecision(decision);
    const message = replay ? "Replay returned the original decision." : title(decision.decision) + ". Decision recorded.";
    setMessage("request-message", message);
    await refreshAccount();
  });
}

async function openDecision(id) {
  await runAction("connection-message", async () => {
    const decision = await request(authorizationPath + "/" + encodeURIComponent(id));
    setMessage("lifecycle-message", "");
    renderDecision(decision);
    get("inspect-title").scrollIntoView({ block: "start" });
    get("inspect-title").setAttribute("tabindex", "-1");
    get("inspect-title").focus({ preventScroll: true });
  });
}

async function runLifecycle(action) {
  if (!state.decision || !state.lifecycleAvailable) return;
  await runAction("lifecycle-message", async () => {
    const id = state.decision.authorizationId;
    const amount = action === "refund" ? minorUnits(get("refund").value) : undefined;
    const key = JSON.stringify([id, action, amount]);
    const operationId = state.pendingOperations.get(key) ?? makeId(action);
    state.pendingOperations.set(key, operationId);
    const payload = { operationId, amountMinor: amount };
    try {
      const result = await request(authorizationPath + "/" + encodeURIComponent(id) + "/" + action, payload);
      state.pendingOperations.delete(key);
      renderBalance(result);
      if (amount !== undefined) get("refund").value = "";
      const label = { clear: "Authorization cleared.", reverse: "Hold reversed.", refund: "Refund recorded." };
      setMessage("lifecycle-message", label[action]);
    } finally {
      await refreshAccount();
    }
  });
}

get("authorization-form").addEventListener("submit", authorize);
get("merchant").addEventListener("change", renderMerchantCategory);
get("new-id").addEventListener("click", () => {
  newAuthorizationId();
  setMessage("request-message", "");
});
get("freeze").addEventListener("click", () => runAction("request-message", async () => {
  const action = state.card.status === "FROZEN" ? "unfreeze" : "freeze";
  renderCard(await request(cardPath + "/" + action, {}));
  setMessage("request-message", action === "freeze" ? "Card frozen." : "Card unfrozen.");
  await refreshAccount();
}));
get("clear").addEventListener("click", () => runLifecycle("clear"));
get("reverse").addEventListener("click", () => runLifecycle("reverse"));
get("refund-form").addEventListener("submit", event => {
  event.preventDefault();
  runLifecycle("refund");
});
for (const button of document.querySelectorAll("[data-preset]")) {
  button.addEventListener("click", () => {
    const preset = presets[button.dataset.preset];
    get("amount").value = preset.amount;
    get("merchant").value = preset.merchant;
    get("country").value = "US";
    renderMerchantCategory();
    newAuthorizationId();
    setMessage("request-message", "");
  });
}
for (const button of document.querySelectorAll(".history-switch button")) {
  button.addEventListener("click", () => {
    for (const view of document.querySelectorAll(".history-switch button")) {
      const active = button === view;
      view.setAttribute("aria-pressed", String(active));
      get(view.getAttribute("aria-controls")).hidden = !active;
    }
  });
}

newAuthorizationId();
setBusy(true);
refreshAccount().finally(() => setBusy(false));

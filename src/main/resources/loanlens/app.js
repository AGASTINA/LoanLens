const workspace = document.querySelector("#workspace");
const pageTitle = document.querySelector("#page-title");
const dateBadge = document.querySelector("#business-date");
const toastBox = document.querySelector("#toast");
let view = "overview";
let selectedApplicationId = null;
let selectedCustomerId = null;
let toastTimer;
const backendUnavailableMessage = "Unable to connect to the LoanLens backend. This Vercel deployment hosts the frontend only; run the Java service locally or configure a hosted API.";

const reportNames = {
  register: "Application register",
  "product-pipeline": "Pipeline by product and status",
  "branch-pipeline": "Pipeline by branch and product",
  disbursements: "Disbursements",
  overdue: "Overdue applications",
  "no-disbursement": "Customers without disbursement",
  "repeat-applicants": "Repeat applicants"
};
const lifecycle = ["DRAFT", "UNDER_REVIEW", "APPROVED", "DISBURSED", "EXIT"];
const journeyStatuses = [...lifecycle, "REJECTED"];
const statusLabels = {
  DRAFT: "Draft",
  UNDER_REVIEW: "Under review",
  APPROVED: "Approved",
  DISBURSED: "Disbursed",
  EXIT: "Exited",
  REJECTED: "Rejected"
};

document.querySelectorAll(".nav-item").forEach(button => {
  button.addEventListener("click", () => showView(button.dataset.view));
});

async function api(path, options = {}) {
  let response;
  try {
    response = await fetch(path, options);
  } catch (error) {
    throw new Error(backendUnavailableMessage);
  }
  const type = response.headers.get("content-type") || "";
  if (!type.includes("json")) {
    throw new Error(backendUnavailableMessage);
  }
  if (!response.ok) {
    const body = type.includes("json") ? await response.json() : { error: await response.text() };
    const message = body.error || `Request failed (${response.status})`;
    throw new Error(/api route not found/i.test(message)
      ? "This feature is unavailable. Restart LoanLens and try again."
      : message);
  }
  return type.includes("json") ? response.json() : response;
}

function formBody(form) {
  return new URLSearchParams(new FormData(form));
}

function post(path, body = new URLSearchParams()) {
  return api(path, { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" }, body });
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, character => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[character]);
}

function money(value) {
  if (value === null || value === undefined || value === "") return "—";
  return new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 2 }).format(Number(value));
}

function statusLabel(status) {
  return statusLabels[status] || status;
}

function toast(message) {
  toastBox.textContent = message;
  toastBox.classList.add("show");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toastBox.classList.remove("show"), 3300);
}

function showView(name) {
  view = name;
  selectedApplicationId = null;
  document.querySelectorAll(".nav-item").forEach(button =>
    button.classList.toggle("active", button.dataset.view === name));
  pageTitle.textContent = name[0].toUpperCase() + name.slice(1);
  renderView().catch(showError);
}

async function renderView() {
  workspace.innerHTML = '<div class="loading">Loading live portfolio…</div>';
  if (view === "overview") return renderOverview();
  if (view === "customers") return renderCustomers();
  if (view === "applications") return renderApplications();
  if (view === "reports") return renderReports();
  if (view === "automation") return renderAutomation();
  if (view === "settings") return renderSettings();
}

function showError(error) {
  workspace.innerHTML = `<div class="card alert">${escapeHtml(error.message)}</div>`;
}

function table(headers, rows, rowAction) {
  if (!rows.length) return '<div class="empty">No records match this view.</div>';
  return `<div class="table-wrap"><table><thead><tr>${headers.map(h => `<th>${escapeHtml(h)}</th>`).join("")}</tr></thead><tbody>${
    rows.map(item => {
      const row = Array.isArray(item) ? item : item.cells;
      return `<tr ${rowAction ? `class="click-row" data-id="${escapeHtml(rowAction(item))}"` : ""}>${
      row.map((cell, index) => `<td>${index === row.length - 1 && statusLabels[cell]
        ? `<span class="status ${escapeHtml(cell)}">${escapeHtml(statusLabel(cell))}</span>` : escapeHtml(cell)}</td>`
      ).join("")}</tr>`;
    }).join("")
  }</tbody></table></div>`;
}

function applicationRows(applications) {
  return applications.map(app => ({ applicationId: app.applicationId, cells: [
    app.applicationNumber, app.customerName, app.product, money(app.requestedAmount), app.status
  ] }));
}

function attachApplicationRows() {
  workspace.querySelectorAll("tr[data-id]").forEach(row =>
    row.addEventListener("click", () => openApplication(row.dataset.id).catch(showError)));
}

async function renderOverview() {
  const [data, overdueData] = await Promise.all([
    api("/api/dashboard"),
    api("/api/reports?type=overdue")
  ]);
  dateBadge.textContent = `Business date · ${data.businessDate}`;
  const counts = {};
  for (const row of data.productPipeline.rows) {
    const status = row[1];
    counts[status] = (counts[status] || 0) + Number(row[2] || 0);
  }
  const total = Object.values(counts).reduce((sum, count) => sum + count, 0);
  workspace.innerHTML = `
    <div class="actions">
      <button class="button" data-action="new-customer">+ Register customer</button>
      <button class="button secondary" data-action="new-application">＋ Start application</button>
      <button class="button secondary" data-action="go-reports">View reports</button>
    </div>
    <div class="grid metrics">
      ${metric("Applications", total, "Across all products")}
      ${metric("In review", counts.UNDER_REVIEW || 0, "Awaiting credit decision")}
      ${metric("Overdue reviews", data.overdueCount, "More than two calendar days")}
      ${metric("Disbursed / exited", (counts.DISBURSED || 0) + (counts.EXIT || 0), "Successful loan outcomes")}
    </div>
    <section class="card journey-card"><div class="section-head"><h2>Loan journey</h2><span class="metric-note">${total} total applications</span></div>
      <div class="journey-stages">${journeyStatuses.map(status => `<div class="journey-stage"><span>${escapeHtml(statusLabel(status))}</span><strong>${counts[status] || 0}</strong></div>`).join("")}</div></section>
    <div class="spacer"></div>
    <div class="grid columns">
      <section class="card"><div class="section-head"><h2>Recent applications</h2><button class="button secondary" data-action="go-applications">All applications</button></div>
        ${table(["Application", "Customer", "Product", "Amount", "Status"], applicationRows(data.recentApplications),
          app => app.applicationId)}</section>
      <section class="card"><h2>Pipeline by product</h2>${productProgress(data.productPipeline)}
        <div class="spacer"></div><h2>Overdue reviews</h2>${overdueCards(overdueData.rows || [])}</section>
    </div>`;
  attachApplicationRows();
  workspace.querySelectorAll("[data-overdue-app]").forEach(button => {
    button.onclick = async () => {
      button.disabled = true;
      try {
        const applicationNumber = button.dataset.overdueApp;
        const applications = await api(`/api/applications?q=${encodeURIComponent(applicationNumber)}`);
        const application = applications.find(item => item.applicationNumber === applicationNumber);
        if (!application) throw new Error("Overdue application is no longer available");
        await openApplication(application.applicationId);
      } catch (error) {
        button.disabled = false;
        toast(error.message);
      }
    };
  });
  workspace.querySelector('[data-action="new-customer"]').onclick = () => showView("customers");
  workspace.querySelector('[data-action="new-application"]').onclick = () => showView("applications");
  workspace.querySelector('[data-action="go-reports"]').onclick = () => showView("reports");
  workspace.querySelector('[data-action="go-applications"]').onclick = () => showView("applications");
}

function metric(label, value, note) {
  return `<div class="card"><div class="metric-label">${escapeHtml(label)}</div><div class="metric-value metric-accent">${escapeHtml(value)}</div><div class="metric-note">${escapeHtml(note)}</div></div>`;
}

function reportTable(data) {
  return table(data.headers, data.rows);
}

function productProgress(data) {
  const products = new Map();
  for (const [product, status, rawCount] of data.rows || []) {
    const count = Number(rawCount) || 0;
    if (!products.has(product)) products.set(product, {});
    products.get(product)[status] = (products.get(product)[status] || 0) + count;
  }
  if (!products.size) return '<div class="empty">No pipeline applications.</div>';
  return `<div class="product-list">${[...products].map(([product, productCounts]) => {
    const total = Object.values(productCounts).reduce((sum, count) => sum + count, 0);
    const segments = journeyStatuses.filter(status => productCounts[status] > 0);
    const description = segments.map(status => `${statusLabel(status)} ${productCounts[status]}`).join(", ");
    return `<div class="product-progress">
      <div class="progress-heading"><strong>${escapeHtml(product)}</strong><span>${total} ${total === 1 ? "application" : "applications"}</span></div>
      <div class="progress-track" role="img" aria-label="${escapeHtml(product)} pipeline: ${escapeHtml(description || "no applications")}">
        ${segments.map(status => `<span class="progress-segment segment-${status.toLowerCase().replace("_", "-")}" style="width:${(productCounts[status] / total) * 100}%"></span>`).join("")}
      </div>
      <div class="progress-legend">${segments.map(status => `<span><i class="legend-dot segment-${status.toLowerCase().replace("_", "-")}"></i>${escapeHtml(statusLabel(status))} ${productCounts[status]}</span>`).join("")}</div>
    </div>`;
  }).join("")}</div>`;
}

function overdueCards(rows) {
  if (!rows.length) return '<div class="success">No overdue reviews.</div>';
  return `<div class="overdue-list">${rows.map(([applicationNumber, customer, amount, daysWaiting]) => `
    <article class="overdue-card">
      <div><strong>${escapeHtml(customer)}</strong><span>${escapeHtml(applicationNumber)} · ${money(amount)}</span></div>
      <span class="overdue-age">${escapeHtml(daysWaiting)} days waiting</span>
      <button class="button secondary" data-overdue-app="${escapeHtml(applicationNumber)}">Review now</button>
    </article>`).join("")}</div>`;
}

async function renderCustomers() {
  workspace.innerHTML = `
    <div class="grid columns">
      <section class="card"><div class="section-head"><h2>Customer directory</h2></div>
        <div class="toolbar"><input id="customer-query" placeholder="Search name, mobile or customer ID"><button class="button" id="search-customers">Search</button><button class="button secondary" id="clear-customer-search" type="button">Clear</button></div>
        <div id="customer-results"></div></section>
      <section class="card form-card"><h2>Register customer</h2>
        <form id="customer-form" class="field-grid">
          ${field("name", "Full name", "text", true)}
          ${field("dateOfBirth", "Date of birth", "date", true)}
          ${field("mobile", "10-digit mobile", "tel", true)}
          ${field("address", "Address", "text")}
          <label class="field full"><span>KYC notes</span><textarea name="kycDetails" maxlength="1000"></textarea></label>
          <div id="customer-form-feedback" class="field full" role="status" aria-live="polite"></div>
          <div class="field full"><button class="button" type="submit">Save customer</button></div>
        </form></section>
    </div>`;
  const form = document.querySelector("#customer-form");
  form.noValidate = true;
  const search = () => searchCustomers(document.querySelector("#customer-query").value)
    .catch(error => showInlineError("#customer-results", error));
  document.querySelector("#search-customers").onclick = search;
  document.querySelector("#clear-customer-search").onclick = () => {
    document.querySelector("#customer-query").value = "";
    search();
  };
  document.querySelector("#customer-query").onkeydown = event => {
    if (event.key === "Enter") {
      event.preventDefault();
      search();
    }
  };
  form.onsubmit = async event => {
    event.preventDefault();
    const values = new FormData(form);
    const errors = [];
    if (!String(values.get("name") || "").trim()) errors.push("Enter the customer's name.");
    if (!values.get("dateOfBirth")) errors.push("Choose the date of birth.");
    if (!/^\d{10}$/.test(String(values.get("mobile") || "").trim())) {
      errors.push("Mobile number must contain exactly 10 digits.");
    }
    const feedback = document.querySelector("#customer-form-feedback");
    if (errors.length) {
      feedback.className = "field full alert";
      feedback.textContent = errors.join(" ");
      return;
    }
    try {
      const customer = await post("/api/customers", formBody(event.target));
      feedback.className = "field full success";
      feedback.textContent = `Customer ${customer.customerId} registered successfully.`;
      toast("Customer registered successfully.");
      event.target.reset();
      document.querySelector("#customer-query").value = "";
      await search();
    } catch (error) {
      feedback.className = "field full alert";
      feedback.textContent = error.message;
      toast(error.message);
    }
  };
  await search();
}

async function searchCustomers(query) {
  const customers = await api(`/api/customers?q=${encodeURIComponent(query)}`);
  const result = document.querySelector("#customer-results");
  if (!customers.length) {
    result.innerHTML = '<div class="empty">No customers found. Register a customer or try another search.</div>';
    return;
  }
  result.innerHTML = `<div class="customer-list">${customers.map(customer => `
    <article class="customer-card">
      <div class="customer-summary"><strong>${escapeHtml(customer.name)}</strong><span>${escapeHtml(customer.mobile)} · Customer ${escapeHtml(customer.customerId)}</span></div>
      <div class="customer-actions"><button class="button secondary" data-customer-start="${escapeHtml(customer.customerId)}">Start application</button></div>
      <details class="customer-details"><summary>Customer details</summary>
        <dl><dt>Date of birth</dt><dd>${escapeHtml(customer.dateOfBirth)}</dd>
          <dt>Address</dt><dd>${escapeHtml(customer.address || "—")}</dd>
          <dt>Notes</dt><dd>${escapeHtml(customer.kycDetails || "—")}</dd></dl>
      </details>
    </article>`).join("")}</div>`;
  result.querySelectorAll("[data-customer-start]").forEach(button => {
    button.onclick = () => {
      selectedCustomerId = button.dataset.customerStart;
      showView("applications");
    };
  });
}

async function renderApplications() {
  workspace.innerHTML = `
    <div class="grid columns">
      <section class="card"><div class="section-head"><h2>Application register</h2></div>
        <div class="toolbar"><input id="application-query" placeholder="Search application, customer or mobile">
          <select id="application-product"><option value="">All products</option><option>PERSONAL</option><option>EDUCATION</option></select>
          <select id="application-status"><option value="">All statuses</option>${journeyStatuses.map(status => `<option value="${status}">${escapeHtml(statusLabel(status))}</option>`).join("")}</select>
          <button class="button" id="search-applications">Search</button></div>
        <div id="application-results"></div></section>
      <section class="card form-card"><h2>Start a draft</h2><div id="draft-container"><div class="loading">Loading customers…</div></div></section>
    </div>`;
  const query = document.querySelector("#application-query");
  const product = document.querySelector("#application-product");
  const status = document.querySelector("#application-status");
  const search = () => searchApplications(query.value, product.value, status.value)
    .catch(error => showInlineError("#application-results", error));
  document.querySelector("#search-applications").onclick = search;
  query.onkeydown = event => {
    if (event.key === "Enter") {
      event.preventDefault();
      search();
    }
  };
  product.onchange = search;
  status.onchange = search;
  try {
    await search();
  } catch (error) {
    showInlineError("#application-results", error);
  }
  try {
    const customers = await api("/api/customers");
    const draftContainer = document.querySelector("#draft-container");
    draftContainer.innerHTML = customers.length
      ? draftForm(customers, { customerId: selectedCustomerId })
      : '<div class="alert">Register a customer before creating an application.</div>';
    selectedCustomerId = null;
    const createForm = document.querySelector("#draft-form");
    if (createForm) {
      createForm.onsubmit = async event => {
        event.preventDefault();
        try {
          const result = await post("/api/applications", formBody(event.target));
          toast(`Draft ${result.applicationId} created`);
          await openApplication(result.applicationId);
        } catch (error) { toast(error.message); }
      };
      document.querySelector("#assess-draft").onclick = () => assessForm(createForm);
    }
  } catch (error) {
    showInlineError("#draft-container", error);
  }
}

async function searchApplications(query, product = "", status = "") {
  const applications = await api(`/api/applications?q=${encodeURIComponent(query)}`);
  const filtered = applications.filter(application =>
    (!product || application.product === product) && (!status || application.status === status));
  document.querySelector("#application-results").innerHTML =
    table(["Application", "Customer", "Product", "Amount", "Status"],
      applicationRows(filtered), app => app.applicationId);
  attachApplicationRows();
}

function showInlineError(selector, error) {
  const target = document.querySelector(selector);
  if (target) target.innerHTML = `<div class="alert">${escapeHtml(error.message || "Could not load data.")}</div>`;
}

function draftForm(customers, application = {}) {
  return `<form id="draft-form" class="field-grid">
    <label class="field full"><span>Customer</span><select name="customerId" required ${application.applicationId ? "disabled" : ""}>${customers.map(customer =>
      `<option value="${customer.customerId}" ${String(customer.customerId) === String(application.customerId) ? "selected" : ""}>${escapeHtml(customer.name)} · ${escapeHtml(customer.mobile)}</option>`).join("")}</select></label>
    ${application.applicationId ? `<input type="hidden" name="customerId" value="${escapeHtml(application.customerId)}">` : ""}
    <label class="field"><span>Product</span><select name="product"><option ${application.product === "PERSONAL" ? "selected" : ""}>PERSONAL</option><option ${application.product === "EDUCATION" ? "selected" : ""}>EDUCATION</option></select></label>
    ${field("amount", "Requested amount (₹)", "number", true, application.requestedAmount || "")}
    ${field("tenureMonths", "Tenure (months)", "number", true, application.tenureMonths || "")}
    ${field("monthlyIncome", "Monthly income (₹)", "number", true, application.monthlyIncome || "")}
    ${field("obligations", "Existing obligations (₹)", "number", false, application.existingMonthlyObligations || "0")}
    ${field("branchCode", "Branch code", "text", false, application.branchCode || "BR-01")}
    ${field("branchName", "Branch name", "text", false, application.branchName || "Central")}
    <div class="field full simulator"><h3>Affordability check</h3>
      <div id="assessment-result" class="muted">Check the monthly payment and affordability against lending policy.</div>
      <button type="button" class="button secondary" id="assess-draft">Calculate EMI & FOIR</button>
    </div>
    <div class="field full form-actions"><button class="button">${application.applicationId ? "Save draft" : "Create draft"}</button></div>
  </form>`;
}

function field(name, label, type, required = false, value = "") {
  return `<label class="field"><span>${escapeHtml(label)}</span><input name="${escapeHtml(name)}" type="${type}" value="${escapeHtml(value)}" ${required ? "required" : ""} ${type === "number" ? 'min="0" step="any"' : ""}></label>`;
}

async function assessForm(form) {
  try {
    const result = await post("/api/eligibility", formBody(form));
    const target = document.querySelector("#assessment-result");
    target.innerHTML = `
      <div class="simulator-result">
        <div class="sim-value"><small>Monthly EMI</small><strong>${money(result.emi)}</strong></div>
        <div class="sim-value"><small>FOIR</small><strong>${result.foirPercentage ?? "—"}%</strong></div>
        <div class="sim-value"><small>Threshold</small><strong>50%</strong></div>
      </div>
      <div class="${result.eligible ? "success" : "alert"}">${result.eligible ? "Eligible on current inputs" : "Review failed rules below"}</div>
      <ul class="rule-list">${(result.reasons || []).map(reason => `<li class="failed">${escapeHtml(reason)}</li>`).join("")}</ul>`;
  } catch (error) { toast(error.message); }
}

async function openApplication(id) {
  selectedApplicationId = id;
  const data = await api(`/api/applications/${encodeURIComponent(id)}`);
  pageTitle.textContent = "Application passport";
  const app = data.application;
  const customers = app.status === "DRAFT" ? await api("/api/customers") : [];
  const eligibilityReasons = JSON.parse(data.eligibilityReasonsJson || "[]");
  const statusIndex = lifecycle.indexOf(app.status);
  workspace.innerHTML = `
    <div class="actions"><button class="button secondary" id="back-applications">← Applications</button></div>
    <section class="card">    <div class="section-head"><div><p class="eyebrow">${escapeHtml(app.applicationNumber)}</p><h2>${escapeHtml(app.customerName)}</h2></div><span class="status ${escapeHtml(app.status)}">${escapeHtml(statusLabel(app.status))}</span></div>
      <div class="tracker">${lifecycle.map((step, index) => `<div class="track-step ${index < statusIndex ? "done" : ""} ${index === statusIndex ? "current" : ""}"><div></div>${escapeHtml(statusLabel(step))}</div>`).join("")}</div>
      <div class="grid metrics">
        ${metric("Product", app.product, `Branch ${app.branchCode || "—"}`)}
        ${metric("Requested", money(app.requestedAmount), `${app.tenureMonths} months`)}
        ${metric("Monthly EMI", money(app.proposedEmi), "Calculated by LOS rules")}
        ${metric("FOIR", app.foirPercentage == null ? "—" : `${app.foirPercentage}%`, "Maximum 50%")}
      </div>
      <div class="${app.eligible === false ? "alert" : app.eligible === true ? "success" : "muted"}">
        ${app.eligible === true ? "Eligibility checks passed." : app.eligible === false ? "Eligibility checks did not pass." : "Eligibility has not been assessed."}
        ${eligibilityReasons.length ? `<ul class="rule-list">${eligibilityReasons.map(reason => `<li class="failed">${escapeHtml(reason)}</li>`).join("")}</ul>` : ""}
      </div>
      <div class="actions">${applicationActions(app)}</div>
      <div id="action-feedback"></div>
    </section>
    ${app.status === "DRAFT" ? `<div class="spacer"></div><section class="card form-card"><h2>Edit draft</h2>${draftForm(customers, app)}</section>` : ""}
    <div class="spacer"></div>
    <section class="card"><h2>Audit timeline</h2>${timeline(data.history)}</section>`;
  document.querySelector("#back-applications").onclick = () => showView("applications");
  const editForm = document.querySelector("#draft-form");
  if (editForm) {
    editForm.onsubmit = async event => {
      event.preventDefault();
      try {
        await post(`/api/applications/${app.applicationId}/edit`, formBody(editForm));
        toast("Draft saved");
        await openApplication(app.applicationId);
      } catch (error) { toast(error.message); }
    };
    document.querySelector("#assess-draft").onclick = () => assessForm(editForm);
  }
  wireApplicationActions(app);
}

function applicationActions(app) {
  if (app.status === "DRAFT") return '<button class="button" data-action="submit">Assess & submit</button>';
  if (app.status === "UNDER_REVIEW") return '<button class="button" data-action="approve">Approve</button><button class="button danger" data-action="reject">Reject</button>';
  if (app.status === "APPROVED") return '<button class="button" data-action="disburse">Record disbursement</button><button class="button secondary" data-action="form">Download application form</button>';
  if (app.status === "DISBURSED" || app.status === "EXIT") return '<button class="button secondary" data-action="form">Download application form</button>';
  return "";
}

function wireApplicationActions(app) {
  const feedback = document.querySelector("#action-feedback");
  const bind = (action, callback) => {
    const button = document.querySelector(`[data-action="${action}"]`);
    if (button) button.onclick = callback;
  };
  bind("submit", async () => {
    try {
      const result = await post(`/api/applications/${app.applicationId}/submit`, new URLSearchParams({ actor: "LoanLens" }));
      feedback.innerHTML = `<div class="${result.eligible ? "success" : "alert"}">EMI ${money(result.emi)} · FOIR ${result.foirPercentage}% · ${result.eligible ? "Eligible" : "Not eligible"}</div><ul class="rule-list">${result.reasons.map(reason => `<li class="failed">${escapeHtml(reason)}</li>`).join("")}</ul>`;
      await openApplication(app.applicationId);
    } catch (error) { toast(error.message); }
  });
  bind("approve", async () => {
    const reviewer = prompt("Reviewer code");
    if (!reviewer) return;
    try {
      await post(`/api/applications/${app.applicationId}/approve`, new URLSearchParams({ reviewer }));
      const formResponse = await fetch(`/api/applications/${app.applicationId}/form`, { method: "POST" });
      if (!formResponse.ok) throw new Error("Approved, but the Application Form could not be generated.");
      downloadBlob(await formResponse.blob(), `application-${app.applicationNumber}.txt`);
      toast("Approved; Application Form generated");
      await openApplication(app.applicationId);
    } catch (error) { toast(error.message); }
  });
  bind("reject", async () => {
    const reviewer = prompt("Reviewer code");
    if (!reviewer) return;
    const reason = prompt("Mandatory rejection reason");
    if (!reason) return;
    await runAction(`/api/applications/${app.applicationId}/reject`, { reviewer, reason }, app.applicationId);
  });
  bind("disburse", async () => {
    const reference = prompt("Unique disbursement reference");
    if (!reference) return;
    await runAction(`/api/applications/${app.applicationId}/disburse`, { reference, actor: "LoanLens" }, app.applicationId);
  });
  bind("form", async () => {
    try {
      const response = await fetch(`/api/applications/${app.applicationId}/form`, { method: "POST" });
      if (!response.ok) throw new Error("Could not generate Application Form");
      downloadBlob(await response.blob(), `application-${app.applicationNumber}.txt`);
    } catch (error) { toast(error.message); }
  });
}

async function runAction(path, values, id) {
  try {
    await post(path, new URLSearchParams(values));
    toast("Application updated");
    await openApplication(id);
  } catch (error) { toast(error.message); }
}

function timeline(history) {
  if (!history.length) return '<div class="empty">No history recorded.</div>';
  return `<div class="timeline">${history.map(item => `<div class="timeline-item"><span class="timeline-mark"></span><div class="timeline-content"><div class="timeline-title">${escapeHtml(item.action)} · ${escapeHtml(statusLabel(item.newStatus))}</div><div class="timeline-meta">${escapeHtml(item.performedBy)} · ${escapeHtml(item.performedAt)}${item.remarks ? ` · ${escapeHtml(item.remarks)}` : ""}</div></div></div>`).join("")}</div>`;
}

async function renderReports() {
  workspace.innerHTML = `
    <section class="card"><div class="section-head"><h2>Portfolio reports</h2></div>
      <div class="toolbar"><select id="report-type">${Object.entries(reportNames).map(([key, name]) => `<option value="${key}">${name}</option>`).join("")}</select>
        <label id="report-period-wrap" class="filter-control"><span>Period</span><select id="report-period"><option>DAILY</option><option>MONTHLY</option><option>QUARTERLY</option></select></label>
        <label id="report-start-wrap" class="filter-control"><span>From</span><input id="report-start" type="date"></label>
        <label id="report-end-wrap" class="filter-control"><span>To</span><input id="report-end" type="date"></label>
        <label id="report-branch-wrap" class="filter-control"><span>Branch</span><input id="report-branch" placeholder="All branches"></label>
        <label id="report-product-wrap" class="filter-control"><span>Product</span><select id="report-product"><option value="">All products</option><option>PERSONAL</option><option>EDUCATION</option></select></label>
        <label id="report-status-wrap" class="filter-control"><span>Status</span><select id="report-status"><option value="">All statuses</option>${journeyStatuses.map(s => `<option value="${s}">${escapeHtml(statusLabel(s))}</option>`).join("")}</select></label>
        <button class="button" id="run-report">Run report</button><button class="button secondary" id="download-report">Export CSV</button></div>
      <div id="report-result" class="empty">Choose a report to view and export.</div>
    </section>`;
  const today = new Date().toISOString().slice(0, 10);
  document.querySelector("#report-start").value = today;
  document.querySelector("#report-end").value = today;
  const typeControl = document.querySelector("#report-type");
  const updateControls = () => {
    const type = typeControl.value;
    const disbursements = type === "disbursements";
    document.querySelector("#report-period-wrap").hidden = !disbursements;
    document.querySelector("#report-start-wrap").hidden = !disbursements;
    document.querySelector("#report-end-wrap").hidden = !disbursements;
    document.querySelector("#report-branch-wrap").hidden = !disbursements;
    document.querySelector("#report-product-wrap").hidden = type !== "register";
    document.querySelector("#report-status-wrap").hidden = type !== "register";
  };
  typeControl.onchange = updateControls;
  updateControls();
  const params = () => {
    const type = typeControl.value;
    const values = { type };
    if (type === "disbursements") Object.assign(values, {
      period: document.querySelector("#report-period").value,
      startDate: document.querySelector("#report-start").value,
      endDate: document.querySelector("#report-end").value,
      branch: document.querySelector("#report-branch").value
    });
    if (type === "register") Object.assign(values, {
      product: document.querySelector("#report-product").value,
      status: document.querySelector("#report-status").value
    });
    return new URLSearchParams(Object.entries(values).filter(([, value]) => value !== ""));
  };
  const validFilters = () => {
    if (typeControl.value !== "disbursements") return true;
    const start = document.querySelector("#report-start").value;
    const end = document.querySelector("#report-end").value;
    if (!start || !end || start > end) {
      toast("Choose a valid date range (start date must not be after end date).");
      return false;
    }
    return true;
  };
  document.querySelector("#run-report").onclick = async () => {
    if (!validFilters()) return;
    try {
      const data = await api(`/api/reports?${params()}`);
      document.querySelector("#report-result").innerHTML = reportTable(data);
    } catch (error) { toast(error.message); }
  };
  document.querySelector("#download-report").onclick = () => {
    if (!validFilters()) return;
    const values = params();
    const type = values.get("type");
    values.delete("type");
    window.location.href = `/api/reports/${encodeURIComponent(type)}/csv?${values}`;
  };
}

async function renderAutomation() {
  workspace.innerHTML = `
    <div class="grid columns">
      <section class="card"><p class="eyebrow">REVIEW REMINDERS</p><h2>Overdue applications</h2>
        <p class="muted" id="overdue-summary">Loading current review status…</p>
        <button class="button" id="run-overdue">Run review checks</button><div id="overdue-result"></div></section>
      <section class="card"><p class="eyebrow">BANKING HANDOFF</p><h2>Eligible loan transfers</h2>
        <p class="muted">Completed disbursements are sent securely and closed after confirmation.</p>
        <button class="button" id="run-core-push">Send eligible loans</button><div id="automation-result"></div></section>
    </div>
    <div class="spacer"></div><section class="card"><div class="section-head"><h2>Recent review checks</h2></div><div id="automation-history"><div class="loading">Loading recent activity…</div></div></section>`;
  document.querySelector("#run-overdue").onclick = async () => {
    try {
      const result = await post("/api/automation/overdue");
      document.querySelector("#overdue-result").innerHTML =
        `<div class="success">${result.applicationsProcessed} reviewed · ${result.alertsCreated} reminders created · run ${result.runId}</div>
        <a class="button secondary" href="/api/automation/overdue-csv?date=${encodeURIComponent(automationDate)}">Download daily report</a>`;
      toast("Review check completed");
      await refreshAutomationHistory();
    }
    catch (error) { toast(error.message); }
  };
  document.querySelector("#run-core-push").onclick = async () => {
    try {
      const result = await post("/api/automation/core-push");
      document.querySelector("#automation-result").innerHTML = `<div class="success">${result.pushed} transferred · ${result.failures} need attention</div>`;
    } catch (error) { toast(error.message); }
  };
  try {
    const data = await api("/api/dashboard");
    automationDate = data.businessDate;
    document.querySelector("#overdue-summary").textContent =
      `${data.overdueCount} overdue review(s) today. Scheduled checks prepare the daily report and reminders.`;
    await refreshAutomationHistory();
  } catch (error) {
    showInlineError("#automation-history", error);
    toast(error.message);
  }
}

let automationDate = "";

async function refreshAutomationHistory() {
  const runs = await api("/api/automation/history");
  const rows = runs.map(run => [
    run.runId, run.startedAt, run.result === "SUCCESS" ? "Completed" : run.result === "FAILED" ? "Needs attention" : "In progress",
    run.applicationsProcessed, run.alertsCreated, run.errorMessage ? "Needs review" : "—"
  ]);
  document.querySelector("#automation-history").innerHTML = table(
    ["Run", "Started", "Result", "Reviewed", "Reminders", "Notes"], rows);
}

async function renderSettings() {
  const settings = await api("/api/settings");
  dateBadge.textContent = `Business date · ${settings.businessDate}`;
  workspace.innerHTML = `
    <section class="card form-card"><p class="eyebrow">WORKSPACE SETTINGS</p><h2>Business date</h2>
      <p class="muted">Adjust the business date for this workspace.</p>
      ${settings.businessDateSimulationEnabled ? `<form id="business-date-form" class="toolbar"><input name="date" type="date" value="${escapeHtml(settings.businessDate)}" required><button class="button">Apply date</button><button class="button secondary" type="button" id="reset-business-date">Reset to today</button></form>
        <div class="success">Business-date adjustment is available. Production dates remain protected.</div>`
          : '<div class="alert">Date adjustment is unavailable in this workspace.</div>'}</section>`;
  const form = document.querySelector("#business-date-form");
  if (form) form.onsubmit = async event => {
    event.preventDefault();
    try {
      const result = await post("/api/settings/business-date", formBody(form));
      dateBadge.textContent = `Business date · ${result.businessDate}`;
      toast(`Business date set to ${result.businessDate}`);
      await renderSettings();
    } catch (error) { toast(error.message); }
  };
  const reset = document.querySelector("#reset-business-date");
  if (reset) reset.onclick = async () => {
    const formData = new URLSearchParams({ date: new Date().toLocaleDateString("sv-SE") });
    try {
      const result = await post("/api/settings/business-date", formData);
      toast(`Business date reset to ${result.businessDate}`);
      await renderSettings();
    } catch (error) { toast(error.message); }
  };
}

function downloadBlob(blob, filename) {
  const link = document.createElement("a");
  link.href = URL.createObjectURL(blob);
  link.download = filename;
  link.click();
  URL.revokeObjectURL(link.href);
}

showView("overview");

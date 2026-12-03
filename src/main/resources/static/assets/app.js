const workspace = document.querySelector("#workspace");
const status = document.querySelector("#status");
const result = document.querySelector("#result");
const accountBar = document.querySelector("#account");

let token = sessionStorage.getItem("returnloopToken");
let account = null;
let imageUrl;

async function request(path, method = "GET", body) {
  const headers = {};
  if (token) headers.Authorization = "Bearer " + token;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const response = await fetch("/api/v1" + path, {method, headers, body: body === undefined ? undefined : JSON.stringify(body)});
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    if (response.status === 401 && token) {
      clearAccount();
      render();
    }
    throw new Error(error.detail || error.title || "Request failed (" + response.status + ")");
  }
  if (response.status === 204) return undefined;
  if (response.headers.get("content-type")?.startsWith("image/")) return response.blob();
  return response.json();
}

function clearAccount() {
  token = null;
  account = null;
  sessionStorage.removeItem("returnloopToken");
}

function report(message, failed = false) {
  status.textContent = message;
  status.dataset.error = String(failed);
}

function show(payload) {
  result.replaceChildren();
  if (imageUrl) URL.revokeObjectURL(imageUrl);
  imageUrl = undefined;
  if (payload instanceof Blob) {
    const img = document.createElement("img");
    imageUrl = URL.createObjectURL(payload);
    img.src = imageUrl;
    img.alt = "Container QR label";
    result.append(img);
    return;
  }
  if (payload === undefined) return;
  const rows = Array.isArray(payload) ? payload : [payload];
  if (!rows.length) {
    result.textContent = "No records yet.";
    return;
  }
  const table = document.createElement("table");
  const keys = Object.keys(rows[0]);
  const head = table.createTHead().insertRow();
  keys.forEach(key => {
    const cell = document.createElement("th");
    cell.scope = "col";
    cell.textContent = key.replaceAll("_", " ");
    head.append(cell);
  });
  const body = table.createTBody();
  rows.forEach(row => {
    const line = body.insertRow();
    keys.forEach(key => line.insertCell().textContent = row[key] ?? "—");
  });
  result.append(table);
}

function renderForm(action) {
  const card = document.createElement("details");
  const summary = document.createElement("summary");
  summary.textContent = action.label;
  card.append(summary);
  const form = document.createElement("form");
  card.append(form);
  for (const field of action.fields ?? []) {
    const label = document.createElement("label");
    label.textContent = field.label;
    const input = document.createElement(field.options ? "select" : "input");
    input.name = field.name;
    input.required = field.required !== false;
    if (field.options) {
      for (const option of field.options) input.add(new Option(option, option));
    } else {
      input.type = field.type || "text";
      if (field.step) input.step = field.step;
      if (field.autocomplete) input.autocomplete = field.autocomplete;
    }
    label.append(input);
    form.append(label);
    field.attach?.(form, input);
  }
  const button = document.createElement("button");
  button.textContent = action.label;
  form.append(button);
  form.addEventListener("submit", async event => {
    event.preventDefault();
    button.disabled = true;
    show();
    report("Working…");
    const values = Object.fromEntries(new FormData(form));
    for (const field of action.fields ?? []) if (field.type === "number") values[field.name] = Number(values[field.name]);
    try {
      if (action.login) {
        token = (await request("/auth/login", "POST", values)).token;
        account = await request("/auth/me");
        sessionStorage.setItem("returnloopToken", token);
        render();
        report("Signed in.");
        return;
      }
      const body = action.body ? action.body(values) : action.method === "POST" ? values : undefined;
      show(await request(typeof action.path === "function" ? action.path(values) : action.path, action.method, body));
      form.querySelectorAll('input[type="password"]').forEach(input => input.value = "");
      report(action.label + " completed.");
    } catch (error) {
      report(error.message, true);
    } finally {
      button.disabled = false;
    }
  });
  return card;
}

const modules = (await Promise.all([
  import("./identity.js").catch(() => ({})),
  import("./packaging.js").catch(() => ({})),
  import("./wallet.js").catch(() => ({}))
])).flatMap(module => module.actions ?? []);

function render() {
  workspace.replaceChildren();
  accountBar.replaceChildren();
  modules.filter(action => action.roles.includes(account?.role ?? "GUEST"))
    .forEach(action => workspace.append(renderForm(action)));
  if (account) {
    const label = document.createElement("span");
    label.textContent = account.role + " · Account " + account.id;
    const logout = document.createElement("button");
    logout.textContent = "Sign out";
    logout.onclick = async () => {
      try {
        await request("/auth/logout", "POST");
        clearAccount();
        render();
        show();
        report("Signed out.");
      } catch (error) {
        report(error.message, true);
      }
    };
    accountBar.append(label, logout);
  }
}

if (token) {
  try { account = await request("/auth/me"); }
  catch { clearAccount(); }
}
render();

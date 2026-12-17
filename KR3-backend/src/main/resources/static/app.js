"use strict";
const $ = (id) => document.getElementById(id);
const ROLE_NAMES = { ADMIN: "Администратор", MANAGER: "Менеджер", VIEWER: "Сотрудник" };
const mainRole = (roles) => ["ADMIN", "MANAGER", "VIEWER"].find((r) => roles.includes(r));
let session = null,
  page = 0,
  resultPage = null,
  currentRows = [],
  cars = [],
  clients = [],
  editingCar = null;
let userPage = 0,
  auditPage = 0,
  userPageData = null,
  auditPageData = null,
  refreshPromise = null;
const showError = (error) => {
  $("notice").textContent = error.message || String(error);
  $("notice").hidden = false;
  window.scrollTo({ top: 0, behavior: "smooth" });
};
const run = (fn) => async (event) => {
  if (event) event.preventDefault();
  $("notice").hidden = true;
  try {
    await fn(event);
  } catch (error) {
    showError(error);
  }
};
async function api(url, options = {}, retry = true) {
  const headers = new Headers(options.headers || {});
  const usedToken = session?.accessToken;
  if (usedToken) headers.set("Authorization", "Bearer " + usedToken);
  if (options.body && !(options.body instanceof FormData) && typeof options.body !== "string") {
    headers.set("Content-Type", "application/json");
    options.body = JSON.stringify(options.body);
  }
  const response = await fetch(url, { ...options, headers, credentials: "same-origin" });
  if (response.status === 401 && retry && session && !url.startsWith("/api/auth/")) {
    if (session.accessToken === usedToken) {
      if (!refreshPromise)
        refreshPromise = api("/api/auth/refresh", { method: "POST" }, false)
          .then((value) => {
            session = value;
            return value;
          })
          .finally(() => {
            refreshPromise = null;
          });
      await refreshPromise;
    }
    return api(url, options, false);
  }
  if (!response.ok) {
    let details;
    try {
      details = await response.json();
    } catch {
      details = {};
    }
    const fields = details.validationErrors
      ? Object.entries(details.validationErrors)
          .map(([key, value]) => `${key}: ${value}`)
          .join("; ")
      : "";
    throw new Error(
      (details.message || details.error || `Ошибка HTTP ${response.status}`) + (fields ? " — " + fields : ""),
    );
  }
  if (response.status === 204) return null;
  if (response.headers.get("content-type")?.includes("application/json")) return response.json();
  return response;
}
function setSession(data) {
  session = data;
  const logged = !!data;
  $("account").hidden = !logged;
  $("loginPanel").hidden = logged;
  $("passwordPanel").hidden = !logged || !data.user.passwordChangeRequired;
  $("app").hidden = !logged || data.user.passwordChangeRequired;
  if (!logged) return;
  $("changePasswordButton").hidden = data.user.passwordChangeRequired;
  $("user").textContent = data.user.displayName + " · " + (ROLE_NAMES[mainRole(data.user.roles)] || data.user.roles.join(", "));
  const admin = data.user.roles.includes("ADMIN"),
    write = admin || data.user.roles.includes("MANAGER");
  document.querySelectorAll("[data-admin]").forEach((e) => (e.hidden = !admin));
  document.querySelectorAll("[data-write]").forEach((e) => (e.hidden = !write));
}
$("loginForm").onsubmit = run(async () => {
  let f = $("loginForm");
  let data = await api(
    "/api/auth/login",
    { method: "POST", body: { email: f.email.value, password: f.password.value, clientType: "WEB" } },
    false,
  );
  f.reset();
  setSession(data);
  if (!data.user.passwordChangeRequired) await initialize();
});
$("passwordForm").onsubmit = run(async () => {
  await api("/api/auth/change-initial-password", {
    method: "POST",
    body: { newPassword: $("passwordForm").password.value },
  });
  session = await api("/api/auth/refresh", { method: "POST" }, false);
  setSession(session);
  await initialize();
});
$("logout").onclick = run(async () => {
  await api("/api/auth/logout", { method: "POST" });
  setSession(null);
});
$("changePasswordButton").onclick = () => {
  $("changePasswordForm").reset();
  $("changePasswordDialog").showModal();
};
$("closeChangePassword").onclick = () => $("changePasswordDialog").close();
$("changePasswordForm").onsubmit = run(async () => {
  let f = $("changePasswordForm");
  await api("/api/auth/change-password", {
    method: "POST",
    body: { currentPassword: f.currentPassword.value, newPassword: f.newPassword.value },
  });
  await api("/api/auth/logout", { method: "POST" });
  $("changePasswordDialog").close();
  f.reset();
  setSession(null);
  $("notice").textContent = "Пароль изменён. Войдите с новым паролем.";
  $("notice").hidden = false;
});
function tab(name) {
  document.querySelectorAll(".tab").forEach((x) => (x.hidden = x.id !== name));
  document.querySelectorAll("#nav button").forEach((x) => x.classList.toggle("active", x.dataset.tab === name));
}
$("nav").onclick = run(async (e) => {
  let name = e.target.dataset.tab;
  if (!name) return;
  tab(name);
  if (name === "requests") await loadRequests();
  if (name === "directory") await loadDirectories();
  if (name === "analytics") await loadAnalytics();
  if (name === "admin") await loadAdmin();
});
async function initialize() {
  tab("requests");
  await loadDirectories();
  await loadRequests();
}
function option(select, value, text) {
  const o = document.createElement("option");
  o.value = value;
  o.textContent = text;
  select.append(o);
}
async function loadDirectories() {
  [cars, clients] = await Promise.all([api("/api/cars"), api("/api/clients")]);
  for (let id of ["requestCar", "filterCar"]) {
    let select = $(id),
      prior = select.value;
    select.replaceChildren();
    if (id === "filterCar") option(select, "", "Все");
    cars.forEach((c) => option(select, c.id, `${c.brand} ${c.model} · ${c.vin}${c.active ? "" : " (отключён)"}`));
    select.value = prior;
  }
  let select = $("requestClient"),
    prior = select.value;
  select.replaceChildren();
  clients.forEach((c) => option(select, c.id, `${c.fullName} · ${c.phone}`));
  select.value = prior;
  $("clientList").replaceChildren(...clients.map((c) => row(`${c.fullName} · ${c.phone}`)));
  $("carList").replaceChildren(
    ...cars.map((c) =>
      row(
        `${c.brand} ${c.model} · ${c.vin} · ${c.status}${c.active ? "" : " · отключён"}`,
        session.user.roles.includes("ADMIN") ? button("Изменить", () => editCar(c)) : null,
        session.user.roles.includes("ADMIN")
          ? button(c.active ? "Отключить" : "Включить", async () => {
              let { id, ...body } = c;
              body.active = !c.active;
              await api("/api/cars/" + id, { method: "PUT", body });
              await loadDirectories();
            })
          : null,
      ),
    ),
  );
}
function row(text, ...elements) {
  let div = document.createElement("div");
  div.className = "row";
  let span = document.createElement("span");
  span.textContent = text;
  div.append(span, ...elements.filter(Boolean));
  return div;
}
function button(label, fn) {
  let b = document.createElement("button");
  b.type = "button";
  b.className = "secondary";
  b.textContent = label;
  b.onclick = run(fn);
  return b;
}
function filterParams() {
  let params = new URLSearchParams();
  for (const [key, value] of new FormData($("filters"))) if (value) params.set(key, value);
  return params;
}
async function loadRequests() {
  let params = filterParams();
  params.set("page", page);
  params.set("size", "15");
  resultPage = await api("/api/requests?" + params);
  currentRows = resultPage.content;
  $("requestRows").replaceChildren(...currentRows.map(requestRow));
  $("pageLabel").textContent =
    `Страница ${resultPage.page + 1} из ${Math.max(resultPage.totalPages, 1)} · Всего ${resultPage.totalElements}`;
  $("prev").disabled = resultPage.first;
  $("next").disabled = resultPage.last;
}
function requestRow(r) {
  let tr = document.createElement("tr");
  let check = document.createElement("input");
  check.type = "checkbox";
  check.value = r.id;
  let td = document.createElement("td");
  td.append(check);
  tr.append(td);
  for (let text of [
    r.externalId,
    r.clientName,
    r.carName,
    r.scheduledAt.replace("T", " ").slice(0, 16),
    r.status,
    r.priority,
  ]) {
    let c = document.createElement("td");
    c.textContent = text;
    tr.append(c);
  }
  let actions = document.createElement("td");
  actions.append(button("Открыть", () => openRequest(r)));
  if (session.user.roles.some((x) => x === "MANAGER" || x === "ADMIN"))
    actions.append(
      " ",
      button(r.archived ? "Восстановить" : "В архив", async () => {
        await api(`/api/requests/${r.id}${r.archived ? "/restore" : ""}`, { method: r.archived ? "POST" : "DELETE" });
        await loadRequests();
      }),
    );
  if (r.archived && session.user.roles.includes("ADMIN"))
    actions.append(
      " ",
      button("Удалить окончательно", async () => {
        if (confirm("Удалить заявку окончательно? Восстановить её будет нельзя.")) {
          await api(`/api/requests/${r.id}/permanent`, { method: "DELETE" });
          await loadRequests();
        }
      }),
    );
  tr.append(actions);
  return tr;
}
$("filters").onsubmit = run(async () => {
  page = 0;
  await loadRequests();
});
$("prev").onclick = run(async () => {
  if (page > 0) {
    page--;
    await loadRequests();
  }
});
$("next").onclick = run(async () => {
  if (resultPage && !resultPage.last) {
    page++;
    await loadRequests();
  }
});
$("bulk").onclick = run(async () => {
  let ids = [...$("requestRows").querySelectorAll("input:checked")].map((x) => x.value);
  if (!ids.length) throw new Error("Выберите заявки");
  let action = $("bulkAction").value,
    value = $("bulkValue").value;
  let result = await api("/api/requests/bulk", {
    method: "POST",
    body: { ids, action, status: action === "SET_STATUS" ? value : null, tag: action.endsWith("TAG") ? value : null },
  });
  let lines = [`Успешно: ${result.succeeded}; ошибок: ${result.failures.length}`];
  for (const failure of result.failures) {
    let request = currentRows.find((x) => x.id === failure.id);
    lines.push(`${request?.externalId || failure.id}: ${failure.message}`);
  }
  $("bulkResult").textContent = lines.join("\n");
  $("bulkResult").hidden = false;
  await loadRequests();
});
async function openRequest(r = null) {
  await loadDirectories();
  let f = $("requestForm");
  f.reset();
  f.elements.id.value = r?.id || "";
  f.version.value = r?.version ?? "";
  f.externalId.value = r?.externalId || "TD-" + crypto.randomUUID().slice(0, 8);
  f.clientId.value = r?.clientId || "";
  f.carId.value = r?.carId || "";
  f.scheduledAt.value = r?.scheduledAt?.slice(0, 16) || "";
  f.durationMinutes.value = r?.durationMinutes || 30;
  f.status.value = r?.status || "NEW";
  f.comment.value = r?.comment || "";
  f.tags.value = r?.tags?.join(", ") || "";
  f.callbackRequested.checked = !!r?.callbackRequested;
  f.clientId.disabled = !!r;
  let canWrite = session.user.roles.some((x) => x === "MANAGER" || x === "ADMIN");
  f.querySelector('button[type="submit"],button:not([type])').hidden = !canWrite || !!r?.archived;
  $("formTitle").textContent = r ? "Заявка " + r.externalId : "Новая заявка";
  $("notesPanel").hidden = !r;
  if (r) await loadNotes(r.id);
  $("requestDialog").showModal();
}
$("newRequest").onclick = run(() => openRequest());
$("closeDialog").onclick = () => $("requestDialog").close();
$("requestForm").onsubmit = run(async () => {
  let f = $("requestForm");
  let input = {
    externalId: f.externalId.value,
    clientId: f.clientId.value,
    carId: f.carId.value,
    scheduledAt: f.scheduledAt.value,
    durationMinutes: Number(f.durationMinutes.value),
    status: f.status.value,
    comment: f.comment.value,
    callbackRequested: f.callbackRequested.checked,
    tags: f.tags.value
      .split(",")
      .map((x) => x.trim())
      .filter(Boolean),
    version: f.elements.id.value ? Number(f.version.value) : null,
  };
  await api("/api/requests" + (f.elements.id.value ? "/" + f.elements.id.value : ""), {
    method: f.elements.id.value ? "PUT" : "POST",
    body: input,
  });
  $("requestDialog").close();
  await loadRequests();
});
async function loadNotes(id) {
  let notes = await api(`/api/requests/${id}/notes`),
    write = session.user.roles.some((x) => x === "MANAGER" || x === "ADMIN");
  $("noteForm").hidden = !write;
  $("notesList").replaceChildren(
    ...notes.map((n) => {
      let buttons = [];
      if (write) {
        buttons.push(
          button("Изменить", async () => {
            let text = prompt("Текст заметки", n.body);
            if (text !== null) {
              await api(`/api/requests/${id}/notes/${n.id}`, {
                method: "PUT",
                body: { body: text, pinned: n.pinned, version: n.version },
              });
              await loadNotes(id);
            }
          }),
        );
        buttons.push(
          button("Удалить", async () => {
            if (confirm("Удалить заметку?")) {
              await api(`/api/requests/${id}/notes/${n.id}`, { method: "DELETE" });
              await loadNotes(id);
            }
          }),
        );
      }
      return row(`${n.pinned ? "📌 " : ""}${n.body} · ${n.author}`, ...buttons);
    }),
  );
}
$("noteForm").onsubmit = run(async () => {
  let f = $("noteForm"),
    id = $("requestForm").elements.id.value;
  await api(`/api/requests/${id}/notes`, { method: "POST", body: { body: f.body.value, pinned: f.pinned.checked } });
  f.reset();
  await loadNotes(id);
});
$("clientForm").onsubmit = run(async () => {
  let f = $("clientForm");
  await api("/api/clients", {
    method: "POST",
    body: {
      fullName: f.fullName.value,
      phone: f.phone.value,
      email: f.email.value || null,
      birthDate: f.birthDate.value,
      licenseNumber: f.licenseNumber.value,
    },
  });
  f.reset();
  await loadDirectories();
});
function editCar(c) {
  editingCar = c;
  let f = $("carForm");
  for (let key of ["brand", "model", "manufactureYear", "vin", "color", "price", "status"])
    f.elements[key].value = c[key];
  f.scrollIntoView({ behavior: "smooth" });
}
$("cancelCar").onclick = () => {
  editingCar = null;
  $("carForm").reset();
};
$("carForm").onsubmit = run(async () => {
  let f = $("carForm"),
    body = Object.fromEntries(new FormData(f));
  body.manufactureYear = Number(body.manufactureYear);
  body.price = Number(body.price);
  body.active = editingCar?.active ?? true;
  body.version = editingCar?.version ?? null;
  await api("/api/cars" + (editingCar ? "/" + editingCar.id : ""), { method: editingCar ? "PUT" : "POST", body });
  editingCar = null;
  f.reset();
  await loadDirectories();
});
async function loadAnalytics() {
  let d = await api("/api/analytics/summary");
  $("metrics").replaceChildren(
    ...[
      ["Всего заявок", d.total],
      ["Не в архиве", d.active],
      ["В архиве", d.archived],
      ["Нужен звонок", d.callbackRequested],
      ["Средняя длительность", d.averageDuration == null ? "—" : `${d.averageDuration.toFixed(1)} мин`],
    ].map(([label, value]) => {
      let x = document.createElement("div");
      x.className = "metric";
      x.textContent = label;
      let v = document.createElement("strong");
      v.textContent = value;
      x.append(v);
      return x;
    }),
  );
  for (const id of ["byCar", "byStatus", "byPriority"])
    $(id).replaceChildren(...d[id].map((x) => row(`${x.name}: ${x.count}`)));
}
$("export").onclick = run(async () => {
  let p = filterParams();
  p.delete("sort");
  let response = await api("/api/requests/export?" + p);
  let blob = await response.blob(),
    url = URL.createObjectURL(blob),
    a = document.createElement("a");
  a.href = url;
  a.download = "requests.csv";
  a.click();
  URL.revokeObjectURL(url);
});
for (const [id, operation] of [
  ["preview", "preview"],
  ["applyImport", "apply"],
])
  $(id).onclick = run(async () => {
    let file = $("csvFile").files[0];
    if (!file) throw new Error("Выберите CSV-файл");
    let body = new FormData();
    body.append("file", file);
    let data = await api(`/api/requests/import/${operation}?mode=${encodeURIComponent($("csvMode").value)}`, {
      method: "POST",
      body,
    });
    $("csvResult").textContent = JSON.stringify(data, null, 2);
  });
async function loadAdmin() {
  await Promise.all([loadUsers(), loadAudit()]);
}
async function loadUsers() {
  let users = await api("/api/admin/users?page=" + userPage + "&size=10");
  userPageData = users;
  $("userList").replaceChildren(
    ...users.content.map((u) =>
      row(
        `${u.displayName} · ${u.email} · ${u.roles.map((r) => ROLE_NAMES[r] || r).join(", ")} · ${u.enabled ? "активен" : "отключён"}`,
        button("Изменить", async () => {
          let name = prompt("Имя", u.displayName);
          if (name === null) return;
          let email = prompt("Почта", u.email);
          if (email === null) return;
          let roleText = prompt("Роли через запятую: VIEWER, MANAGER, ADMIN", u.roles.join(", "));
          if (roleText === null) return;
          let roles = roleText
            .split(",")
            .map((x) => x.trim().toUpperCase())
            .filter(Boolean);
          let enabled = confirm("Учётная запись активна? OK — да, Отмена — нет.");
          await api("/api/admin/users/" + u.id, {
            method: "PUT",
            body: { displayName: name, email, roles, enabled, version: u.version },
          });
          await loadUsers();
        }),
        button("Сброс пароля", async () => {
          let temporaryPassword = prompt("Новый временный пароль");
          if (temporaryPassword)
            await api(`/api/admin/users/${u.id}/reset-password`, { method: "POST", body: { temporaryPassword } });
        }),
      ),
    ),
  );
  $("userPageLabel").textContent =
    `Страница ${users.page + 1} из ${Math.max(users.totalPages, 1)} · Всего ${users.totalElements}`;
  $("prevUsers").disabled = users.first;
  $("nextUsers").disabled = users.last;
}
$("prevUsers").onclick = run(async () => {
  if (userPage > 0) {
    userPage--;
    await loadUsers();
  }
});
$("nextUsers").onclick = run(async () => {
  if (userPageData && !userPageData.last) {
    userPage++;
    await loadUsers();
  }
});
$("userForm").onsubmit = run(async () => {
  let f = $("userForm");
  await api("/api/admin/users", {
    method: "POST",
    body: {
      displayName: f.displayName.value,
      email: f.email.value,
      temporaryPassword: f.password.value,
      roles: [f.role.value],
    },
  });
  f.reset();
  userPage = 0;
  await loadUsers();
});
async function loadAudit() {
  let params = new URLSearchParams(new FormData($("auditFilters")));
  params.set("page", auditPage);
  params.set("size", "10");
  let data = await api("/api/admin/audit?" + params);
  auditPageData = data;
  $("auditList").replaceChildren(
    ...data.content.map((x) => row(`${x.occurredAt} · ${x.actorEmail || "система"} · ${x.eventType} · ${x.summary}`)),
  );
  $("auditPageLabel").textContent =
    `Страница ${data.page + 1} из ${Math.max(data.totalPages, 1)} · Всего ${data.totalElements}`;
  $("prevAudit").disabled = data.first;
  $("nextAudit").disabled = data.last;
}
$("auditFilters").onsubmit = run(async () => {
  auditPage = 0;
  await loadAudit();
});
$("prevAudit").onclick = run(async () => {
  if (auditPage > 0) {
    auditPage--;
    await loadAudit();
  }
});
$("nextAudit").onclick = run(async () => {
  if (auditPageData && !auditPageData.last) {
    auditPage++;
    await loadAudit();
  }
});
(async () => {
  try {
    let data = await api("/api/auth/refresh", { method: "POST" }, false);
    setSession(data);
    if (!data.user.passwordChangeRequired) await initialize();
  } catch {
    setSession(null);
  }
})();

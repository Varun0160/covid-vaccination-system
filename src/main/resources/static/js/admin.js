requireRole("ADMIN", "admin-login.html");

let requestCounter = 0;
let searchTimer;

// ---------- Summary counters ----------
async function loadSummary() {
    try {
        const res = await authFetch("/api/admin/summary");
        if (!res.ok) return;
        const s = await res.json();
        document.getElementById("stat-total").textContent = s.total;
        document.getElementById("stat-full").textContent = s.fullyVaccinated;
        document.getElementById("stat-partial").textContent = s.partiallyVaccinated;
        document.getElementById("stat-none").textContent = s.notVaccinated;
    } catch (e) { /* the users table shows connection errors */ }
}

// ---------- User table ----------
async function loadUsers() {
    const myRequest = ++requestCounter;   // number this request

    const params = new URLSearchParams();
    const search = document.getElementById("search").value.trim();
    const status = document.getElementById("statusFilter").value;
    if (search) params.set("search", search);
    if (status) params.set("status", status);

    try {
        const res = await authFetch("/api/admin/users?" + params);
        if (myRequest !== requestCounter) return;   // a newer request exists: ignore this old answer
        if (!res.ok) {
            flash(await errorText(res, "Could not load users"), "error");
            return;
        }
        renderRows(await res.json());
    } catch (e) {
        if (e.message !== "Session expired") flash("Cannot reach the server.", "error");
    }
}

function renderRows(users) {
    const tbody = document.getElementById("rows");
    tbody.replaceChildren();

    if (users.length === 0) {
        const tr = el("tr");
        const td = el("td", "empty", "No users match.");
        td.colSpan = 6;
        tr.append(td);
        tbody.append(tr);
        return;
    }

    for (const u of users) {
        const tr = el("tr");
        tr.append(
            el("td", null, u.name),
            el("td", null, u.email),
            el("td", null, u.phone || "-"),
            vaccineCell(u.vaccineA, u.bookedAppointmentIdA),
            vaccineCell(u.vaccineB, u.bookedAppointmentIdB)
        );
        const overall = el("td");
        overall.append(badge(u.overall));
        tr.append(overall);
        tbody.append(tr);
    }
}

// One table cell: a status badge, plus a button if an appointment is waiting
function vaccineCell(status, bookedId) {
    const td = el("td");
    td.append(badge(status));
    if (bookedId) {
        const btn = el("button", "btn btn-small", "Mark completed");
        btn.onclick = () => completeAppointment(bookedId, btn);
        td.append(btn);
    }
    return td;
}

// ---------- Action ----------
async function completeAppointment(id, button) {
    if (!confirm("Mark this appointment as completed? A certificate will become available to the user.")) {
        return;
    }
    button.disabled = true;
    try {
        const res = await authFetch("/api/admin/appointments/" + id + "/complete", { method: "PUT" });
        if (res.ok) {
            flash("Appointment marked as completed.", "success");
            await Promise.all([loadSummary(), loadUsers()]);
            return;
        }
        flash(await errorText(res, "Could not complete the appointment"), "error");
    } catch (e) {
        if (e.message !== "Session expired") flash("Cannot reach the server.", "error");
    }
    button.disabled = false;
}

// ---------- Search and filter events ----------
document.getElementById("search").addEventListener("input", () => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(loadUsers, 300);   // debounce: wait 300 ms after the last keystroke
});
document.getElementById("statusFilter").addEventListener("change", loadUsers);

loadSummary();
loadUsers();
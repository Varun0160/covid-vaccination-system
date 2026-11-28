requireRole("USER", "user-login.html");

function todayString() {
    return new Date().toLocaleDateString("en-CA");   // gives YYYY-MM-DD in local time
}

// ---------- Load everything ----------
async function loadDashboard() {
    try {
        // Three requests at the same time
        const [meRes, statusRes, apptRes] = await Promise.all([
            authFetch("/api/user/me"),
            authFetch("/api/user/status"),
            authFetch("/api/user/appointments")
        ]);

        if (!meRes.ok || !statusRes.ok || !apptRes.ok) {
            flash("Could not load your data. Please refresh.", "error");
            return;
        }

        const me = await meRes.json();
        const status = await statusRes.json();
        const appointments = await apptRes.json();

        renderDetails(me);
        renderStatus(status, appointments);
    } catch (e) {
        if (e.message !== "Session expired") {
            flash("Cannot reach the server. Is the backend running?", "error");
        }
    }
}

// ---------- Render: details ----------
function renderDetails(me) {
    document.getElementById("welcome").textContent = "Welcome, " + me.name;

    const box = document.getElementById("details");
    box.replaceChildren();   // clear old content
    const fields = [["Name", me.name], ["Email", me.email], ["Phone", me.phone], ["Age", me.age]];
    for (const [label, value] of fields) {
        const item = el("div");
        item.append(el("div", "label", label), el("div", "value", String(value)));
        box.append(item);
    }
}

// ---------- Render: status and cards ----------
function renderStatus(status, appointments) {
    document.getElementById("overall").replaceChildren(badge(status.overall));

    const cards = document.getElementById("cards");
    cards.replaceChildren(
        renderCard("A", status.vaccineA, appointments),
        renderCard("B", status.vaccineB, appointments)
    );
}

function renderCard(type, status, appointments) {
    const card = el("div", "vaccine-card " + status.toLowerCase());

    const head = el("div", "card-head");
    head.append(el("h3", null, "Vaccine " + type), badge(status));
    card.append(head);

    const done = appointments.find(a => a.vaccineType === type && a.status === "COMPLETED");
    const booked = appointments.find(a => a.vaccineType === type && a.status === "BOOKED");

    if (status === "COMPLETED" && done) {
        card.append(el("p", "muted", "Vaccinated on " + done.completedDate));
        card.append(el("p", "muted", "Certificate no: " + done.certificateNumber));
        const btn = el("button", "btn", "Download certificate");
        btn.onclick = () => downloadCertificate(type, btn);
        card.append(btn);

    } else if (status === "BOOKED" && booked) {
        card.append(el("p", null, "Appointment on " + booked.appointmentDate));
        card.append(el("p", "muted", "Waiting for the clinic to confirm your vaccination."));

    } else if (status === "PENDING") {
        card.append(el("p", "muted", "Choose a date for your appointment."));
        const input = el("input");
        input.type = "date";
        input.min = todayString();   // the browser blocks past dates (the server checks too)
        const btn = el("button", "btn", "Book appointment");
        btn.onclick = () => bookAppointment(type, input, btn);
        card.append(input, btn);

    } else {   // LOCKED
        card.append(el("p", "muted", "Complete Vaccine A first."));
        const btn = el("button", "btn", "Book appointment");
        btn.disabled = true;
        card.append(btn);
    }
    return card;
}

// ---------- Actions ----------
async function bookAppointment(type, input, button) {
    if (!input.value) {
        flash("Please choose a date first.", "error");
        return;
    }
    button.disabled = true;
    button.textContent = "Booking...";
    try {
        const res = await authFetch(
            "/api/user/book?type=" + type + "&date=" + encodeURIComponent(input.value),
            { method: "POST" });
        if (res.ok) {
            flash("Vaccine " + type + " booked for " + input.value + ".", "success");
            await loadDashboard();   // redraw the cards with the new status
            return;
        }
        flash(await errorText(res, "Booking failed"), "error");
    } catch (e) {
        if (e.message !== "Session expired") flash("Cannot reach the server.", "error");
    }
    button.disabled = false;
    button.textContent = "Book appointment";
}

async function downloadCertificate(type, button) {
    button.disabled = true;
    try {
        const res = await authFetch("/api/user/certificate/" + type);
        if (!res.ok) {
            flash(await errorText(res, "Could not download the certificate"), "error");
            return;
        }
        const blob = await res.blob();                  // the PDF bytes
        const url = URL.createObjectURL(blob);          // a temporary local address for them
        const link = document.createElement("a");
        link.href = url;
        link.download = "vaccine-" + type + "-certificate.pdf";
        document.body.append(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(url);                       // free the memory
    } catch (e) {
        if (e.message !== "Session expired") flash("Cannot reach the server.", "error");
    } finally {
        button.disabled = false;
    }
}

loadDashboard();
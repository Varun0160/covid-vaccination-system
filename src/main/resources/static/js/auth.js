// ================= Session storage =================
const TOKEN_KEY = "token";
const NAME_KEY = "name";
const ROLE_KEY = "role";

function saveSession(data) {
    localStorage.setItem(TOKEN_KEY, data.token);
    localStorage.setItem(NAME_KEY, data.name);
    localStorage.setItem(ROLE_KEY, data.role);
}

function getToken() { return localStorage.getItem(TOKEN_KEY); }
function getName()  { return localStorage.getItem(NAME_KEY); }
function getRole()  { return localStorage.getItem(ROLE_KEY); }

function logout() {
    const role = getRole();
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(NAME_KEY);
    localStorage.removeItem(ROLE_KEY);
    window.location.href = role === "ADMIN" ? "admin-login.html" : "user-login.html";
}

// Page guard: call at the top of a dashboard.
// Sends you to the login page if you are not logged in with the right role.
function requireRole(role, loginPage) {
    if (!getToken() || getRole() !== role) {
        window.location.href = loginPage;
    }
}

// ================= Messages =================
function showMessage(text, type) {
    const box = document.getElementById("message");
    box.textContent = text;            // textContent (not innerHTML) so text can never run as code
    box.className = "message " + type; // "message error" or "message success"
}

function clearMessage() {
    const box = document.getElementById("message");
    box.textContent = "";
    box.className = "message";
}

// ================= API helpers =================

// Public calls (login, register): sends JSON, returns { ok, data }.
async function postJson(url, body) {
    const res = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body)
    });
    let data = null;
    try { data = await res.json(); } catch (e) { /* response had no JSON body */ }
    return { ok: res.ok, status: res.status, data };
}

// Protected calls: adds the token. If the server says 401, the session has
// expired, so we log out. Day 8 uses this for every dashboard request.
async function authFetch(url, options = {}) {
    const res = await fetch(url, {
        ...options,
        headers: { ...(options.headers || {}), Authorization: "Bearer " + getToken() }
    });
    if (res.status === 401) {
        logout();
        throw new Error("Session expired");
    }
    return res;
}

// ================= Login (shared by user and admin pages) =================
async function submitLogin(event, endpoint, redirectPage) {
    event.preventDefault();               // stop the browser's default form reload
    clearMessage();

    const button = event.target.querySelector("button[type=submit]");
    const email = document.getElementById("email").value.trim();
    const password = document.getElementById("password").value;

    button.disabled = true;               // prevent double clicks
    button.textContent = "Signing in...";

    try {
        const result = await postJson(endpoint, { email, password });
        if (result.ok) {
            saveSession(result.data);
            window.location.href = redirectPage;
        } else {
            showMessage(result.data?.message || "Login failed", "error");
        }
    } catch (e) {
        showMessage("Cannot reach the server. Is the backend running?", "error");
    } finally {
        button.disabled = false;
        button.textContent = "Login";
    }
}

// ================= Register =================
async function submitRegister(event) {
    event.preventDefault();
    clearMessage();

    const password = document.getElementById("password").value;
    const confirm = document.getElementById("confirmPassword").value;
    if (password !== confirm) {
        showMessage("Passwords do not match", "error");
        return;
    }

    const button = event.target.querySelector("button[type=submit]");
    button.disabled = true;
    button.textContent = "Creating account...";

    const body = {
        name: document.getElementById("name").value.trim(),
        email: document.getElementById("email").value.trim(),
        password: password,
        phone: document.getElementById("phone").value.trim(),
        age: Number(document.getElementById("age").value)
    };

    try {
        const result = await postJson("/api/auth/register", body);
        if (result.ok) {
            showMessage("Account created! Redirecting to login...", "success");
            setTimeout(() => { window.location.href = "user-login.html"; }, 1500);
            return;                           // keep the button disabled while redirecting
        }
        showMessage(result.data?.message || "Registration failed", "error");
    } catch (e) {
        showMessage("Cannot reach the server. Is the backend running?", "error");
    }
    button.disabled = false;
    button.textContent = "Register";
}


// ================= Shared dashboard helpers =================

// Create an element safely: el("p", "muted", "some text")
function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
}

// Read the "message" field of an error response from the backend
async function errorText(res, fallback) {
    try {
        const data = await res.json();
        return data.message || fallback;
    } catch (e) {
        return fallback;
    }
}

// Show a message that disappears after 5 seconds
let flashTimer;
function flash(text, type) {
    showMessage(text, type);
    clearTimeout(flashTimer);
    flashTimer = setTimeout(clearMessage, 5000);
}

// Colored label for a status
const STATUS_LABEL = {
    COMPLETED: "Completed",
    BOOKED: "Booked",
    PENDING: "Pending",
    LOCKED: "Locked",
    FULLY_VACCINATED: "Fully vaccinated",
    PARTIALLY_VACCINATED: "Partially vaccinated",
    NOT_VACCINATED: "Not vaccinated"
};

function badge(status) {
    return el("span", "badge " + status.toLowerCase(), STATUS_LABEL[status] || status);
}

// On a login page: if the right kind of session already exists, skip the login form
function redirectIfLoggedIn(role, dashboardPage) {
    if (getToken() && getRole() === role) {
        window.location.href = dashboardPage;
    }
}

// ================= Forgot / reset password =================
function currentPortal() {
    return new URLSearchParams(window.location.search).get("portal") === "admin" ? "admin" : "user";
}

async function submitForgot(event) {
    event.preventDefault();
    clearMessage();

    const button = event.target.querySelector("button[type=submit]");
    const email = document.getElementById("email").value.trim();

    button.disabled = true;
    button.textContent = "Sending...";
    try {
        const result = await postJson("/api/auth/" + currentPortal() + "/forgot-password", { email });
        if (result.ok) {
            showMessage(result.data?.message || "If that email is registered, a reset link has been sent.", "success");
        } else {
            showMessage(result.data?.message || "Request failed", "error");
        }
    } catch (e) {
        showMessage("Cannot reach the server. Is the backend running?", "error");
    } finally {
        button.disabled = false;
        button.textContent = "Send reset link";
    }
}

async function submitReset(event, token) {
    event.preventDefault();
    clearMessage();

    const password = document.getElementById("password").value;
    const confirm = document.getElementById("confirmPassword").value;
    if (password !== confirm) {
        showMessage("Passwords do not match", "error");
        return;
    }

    const button = event.target.querySelector("button[type=submit]");
    button.disabled = true;
    button.textContent = "Saving...";
    try {
        const result = await postJson("/api/auth/reset-password", { token, newPassword: password });
        if (result.ok) {
            showMessage("Password changed. Redirecting to login...", "success");
            const page = result.data.role === "ADMIN" ? "admin-login.html" : "user-login.html";
            setTimeout(() => { window.location.href = page; }, 1500);
            return;                       // keep the button disabled while redirecting
        }
        showMessage(result.data?.message || "Could not reset the password", "error");
    } catch (e) {
        showMessage("Cannot reach the server. Is the backend running?", "error");
    }
    button.disabled = false;
    button.textContent = "Change password";
}
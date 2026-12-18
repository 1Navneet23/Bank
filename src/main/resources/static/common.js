const $ = id => document.getElementById(id);

const esc = s => String(s ?? '').replace(/[&<>"']/g,
    c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const badge = s => `<span class="badge ${esc(s)}">${esc(s)}</span>`;
const money = n => Number(n).toLocaleString('en-IN', {minimumFractionDigits: 2, maximumFractionDigits: 2});
const short = id => id ? String(id).slice(0, 8) : '-';

const newId = () => 'T' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6);

function show(text, ok) {
    const m = $('msg');
    m.textContent = text;
    m.className = text ? (ok ? 'ok' : 'err') : '';
    if (text) m.scrollIntoView({behavior: 'smooth', block: 'nearest'});
}

function saveLogin(token, role, username) {
    sessionStorage.setItem('token', token);
    sessionStorage.setItem('role', role);
    sessionStorage.setItem('user', username);
}

function logout() {
    sessionStorage.clear();
    location.href = 'login.html';
}

function homePage(role) {
    return role === 'ADMIN' ? 'admin.html' : 'customer.html';
}


function requireLogin(role) {
    const mine = sessionStorage.getItem('role');
    if (!sessionStorage.getItem('token')) { location.href = 'login.html'; return false; }
    if (mine !== role) { location.href = homePage(mine); return false; }
    return true;
}

function initHeader() {
    const role = sessionStorage.getItem('role');
    const adminLink = $('adminLink'), customerLink = $('customerLink');
    if (adminLink && role !== 'ADMIN') adminLink.style.display = 'none';
    if (customerLink && role === 'ADMIN') customerLink.style.display = 'none';
    const who = $('who');
    if (who) {
        who.innerHTML = `${esc(sessionStorage.getItem('user'))} (${esc(role)}) `
            + `<button onclick="logout()">Log out</button>`;
    }
}


async function call(method, url, body) {
    const headers = {'Content-Type': 'application/json'};
    const token = sessionStorage.getItem('token');
    if (token) headers['Authorization'] = 'Bearer ' + token;
    try {
        const res = await fetch(url, {method, headers, body: body ? JSON.stringify(body) : undefined});

        if (res.status === 401 && !url.startsWith('/api/auth/')) { logout(); }
        let data = null;
        try { data = await res.json(); } catch (e) {}
        return {ok: res.ok, status: res.status, data};
    } catch (e) {
        return {ok: false, status: 0, data: {message: 'Cannot reach the server'}};
    }
}
async function openAnother() {
    const r = await call('POST', '/api/me/accounts');
    if (!r.ok) { show(why(r), false); return; }
    show('New account opened: ' + r.data.accountId, true);
    loadList(false);
}

const why = r => (r.data && (r.data.reason || r.data.message)) || ('Error ' + r.status);
// const $ = id => document.getElementById(id);
//
// const esc = s => String(s ?? '').replace(/[&<>"']/g,
//     c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
// const badge = s => `<span class="badge ${esc(s)}">${esc(s)}</span>`;
// const money = n => Number(n).toLocaleString('en-IN', {minimumFractionDigits: 2, maximumFractionDigits: 2});
// const short = id => id ? String(id).slice(0, 8) : '-';
//
// const newId = () => 'T' + Date.now().toString(36) + Math.random().toString(36).slice(2, 6);
//
// function show(text, ok) {
//     const m = $('msg');
//     m.textContent = text;
//     m.className = text ? (ok ? 'ok' : 'err') : '';
// }
//
// async function call(method, url, body) {
//     try {
//         const res = await fetch(url, {
//             method,
//             headers: {'Content-Type': 'application/json'},
//             body: body ? JSON.stringify(body) : undefined
//         });
//         let data = null;
//         try { data = await res.json(); } catch (e) {}
//         return {ok: res.ok, status: res.status, data};
//     } catch (e) {
//         return {ok: false, status: 0, data: {message: 'Cannot reach the server'}};
//     }
// }
//
// const why = r => (r.data && (r.data.reason || r.data.message)) || ('Error ' + r.status);
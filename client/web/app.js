'use strict';

const $ = id => document.getElementById(id);
const show = (node, on = true) => node.classList.toggle('hidden', !on);
function el(tag, attrs = {}, ...children) {
  const n = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'class') n.className = v;
    else if (k.startsWith('on')) n.addEventListener(k.slice(2), v);
    else if (v !== false && v != null) n.setAttribute(k, v === true ? '' : v);
  }
  for (const c of children.flat()) if (c != null) n.append(c instanceof Node ? c : document.createTextNode(String(c)));
  return n;
}
const initial = name => (name || '?').trim().charAt(0).toUpperCase() || '?';
// Initials and avatar colour chosen exactly as the desktop app does (Theme.initials / Theme.paintAvatar).
const initials = name => {
  const parts = (name || '').trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return '?';
  return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
};
const javaHash = s => { let h = 0; for (const ch of String(s || '')) h = (Math.imul(31, h) + ch.charCodeAt(0)) | 0; return h; };
const tone = name => 'c' + (((javaHash(name) % 6) + 6) % 6);
function icon(id, cls = '') {
  const ns = 'http://www.w3.org/2000/svg', svg = document.createElementNS(ns, 'svg'), use = document.createElementNS(ns, 'use');
  svg.setAttribute('class', ('ic ' + cls).trim()); use.setAttribute('href', '#' + id); svg.append(use);
  return svg;
}
function avatar(name, group, online) {
  return el('div', { class: 'avatar ' + (group ? 'group' : tone(name)) }, group ? icon('i-group') : initials(name),
    online == null ? null : el('span', { class: 'dot' + (online ? ' on' : '') }));
}
function connState(ok, text) {
  const c = $('conn-state'); if (!c) return;
  c.className = 'conn ' + (ok ? 'ok' : 'bad'); c.title = text;
}
const MAX_ID = '9223372036854775807';

const encoder = new TextEncoder(), decoder = new TextDecoder();
function encode(type, id, rows) {
  const parts = []; let size = 0;
  const str = s => { const b = encoder.encode(s == null ? '' : String(s)); parts.push(b); size += 4 + b.length; };
  const int = v => { parts.push(v | 0); size += 4; };
  str(type); int(id); int(rows.length);
  for (const r of rows) { int(r.length); for (const f of r) str(f); }
  const buf = new ArrayBuffer(size), dv = new DataView(buf), u8 = new Uint8Array(buf); let o = 0;
  for (const p of parts) {
    if (typeof p === 'number') { dv.setInt32(o, p); o += 4; }
    else { dv.setInt32(o, p.length); o += 4; u8.set(p, o); o += p.length; }
  }
  return buf;
}
function decode(buf) {
  const dv = new DataView(buf), u8 = new Uint8Array(buf); let o = 0;
  const int = () => { const v = dv.getInt32(o); o += 4; return v; };
  const str = () => { const n = int(); const s = decoder.decode(u8.subarray(o, o + n)); o += n; return s; };
  const type = str(), id = int(), n = int(), rows = [];
  for (let i = 0; i < n; i++) { const m = int(), r = []; for (let j = 0; j < m; j++) r.push(str()); rows.push(r); }
  return { type, id, rows, fields: rows[0] || [] };
}

// The ID is kept in a cookie as well: cookies are shared by http:// and https:// on the same address, so a browser
// approved once stays approved when it switches to the secure address for calls.
function browserId() {
  const valid = v => /^[0-9a-f-]{36}$/i.test(v || '');
  const cookie = (document.cookie.match(/(?:^|;\s*)campus_browser=([0-9a-fA-F-]{36})/) || [])[1];
  let id = valid(cookie) ? cookie : localStorage.getItem('campus.browserId');
  if (!valid(id)) {
    id = crypto.randomUUID ? crypto.randomUUID()
      : ([1e7] + -1e3 + -4e3 + -8e3 + -1e11).replace(/[018]/g, c => (c ^ crypto.getRandomValues(new Uint8Array(1))[0] & 15 >> c / 4).toString(16));
  }
  localStorage.setItem('campus.browserId', id);
  if (cookie !== id) document.cookie = 'campus_browser=' + id + '; max-age=315360000; path=/; SameSite=Lax';
  return id;
}

// Plain http:// opens sign-in at once (no certificate warning); browsers allow the microphone and camera only on
// https://, so calls offer the secure address of the same server.
const web = { https: 443 };
fetch('/net.json', { cache: 'no-store' }).then(r => r.json()).then(d => { if (d.https > 0) web.https = d.https; }).catch(() => {});
function secureAddress() {
  return 'https://' + location.hostname + (web.https === 443 ? '' : ':' + web.https) + location.pathname;
}
function mediaAllowed() { return window.isSecureContext && navigator.mediaDevices && navigator.mediaDevices.getUserMedia; }

const conn = {
  ws: null, next: 1, waiting: new Map(), online: false,
  open() {
    return new Promise((resolve, reject) => {
      let settled = false;
      const done = (ok, value) => { if (!settled) { settled = true; (ok ? resolve : reject)(value); } };
      let ws;
      try { ws = new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`); } catch (e) { done(false, { offline: true }); return; }
      ws.binaryType = 'arraybuffer';
      this.ws = ws;
      const timer = setTimeout(() => { done(false, { offline: true }); ws.close(); }, 8000);
      ws.onopen = () => {
        ws.send(encode('WEB_HELLO', 0, [[browserId()]]));
        this.request('PING').then(() => { clearTimeout(timer); this.online = true; done(true); })
          .catch(e => { clearTimeout(timer); if (!e.denied) done(false, { offline: true }); });
      };
      ws.onmessage = ev => {
        const p = decode(ev.data);
        if (p.type === 'DENIED') {
          const f = p.fields;
          const denied = { denied: f[0] || 'BLOCKED', ip: f[1] || '', message: f[2] || 'This computer is not allowed to use Campus Connect.' };
          clearTimeout(timer);
          this.failAll(denied);
          if (settled) app.denied(denied); else done(false, denied);
          return;
        }
        if (p.type === 'EVENT') return app.changed();
        if (p.type === 'CALL_EVENT') return calls.event(p.fields);
        if (p.type === 'CALL_MEDIA') return calls.media(p.fields);
        if (p.type === 'NOTICE') return;
        const w = this.waiting.get(p.id);
        if (w) { this.waiting.delete(p.id); p.type === 'ERROR' ? w.reject(new Error(p.fields[0] || 'Request failed')) : w.resolve(p.rows); }
      };
      ws.onclose = () => {
        clearTimeout(timer);
        const was = this.online; this.online = false;
        if (this.ws === ws) this.ws = null;
        this.failAll({ offline: true, message: 'Connection to the server was lost.' });
        if (!settled) done(false, { offline: true });
        else if (was) app.lost();
      };
    });
  },
  failAll(reason) {
    for (const w of this.waiting.values()) w.reject(Object.assign(new Error(reason.message || 'Disconnected'), reason));
    this.waiting.clear();
  },
  request(type, ...fields) { return this.requestRows(type, [fields]); },
  requestRows(type, rows) {
    return new Promise((resolve, reject) => {
      if (!this.ws || this.ws.readyState !== 1) { reject(Object.assign(new Error('Not connected to the server'), { offline: true })); return; }
      const id = this.next++;
      this.waiting.set(id, { resolve, reject });
      this.ws.send(encode(type, id, rows));
      setTimeout(() => { const w = this.waiting.get(id); if (w) { this.waiting.delete(id); w.reject(new Error('The server did not answer')); } }, 20000);
    });
  },
  send(type, ...fields) { if (this.ws && this.ws.readyState === 1 && this.ws.bufferedAmount < 1_000_000) this.ws.send(encode(type, 0, [fields])); },
  close() { const ws = this.ws; this.online = false; this.ws = null; if (ws) ws.close(); }
};

const sound = {
  ctx: null,
  context() {
    if (!this.ctx) { const C = window.AudioContext || window.webkitAudioContext; if (!C) return null; this.ctx = new C(); }
    if (this.ctx.state === 'suspended') this.ctx.resume().catch(() => {});
    return this.ctx;
  },
  tone(freq, start, length, volume = 0.18) {
    const ctx = this.context(); if (!ctx) return;
    const o = ctx.createOscillator(), g = ctx.createGain(), t = ctx.currentTime + start;
    o.type = 'sine'; o.frequency.value = freq;
    g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(volume, t + 0.02); g.gain.exponentialRampToValueAtTime(0.0001, t + length);
    o.connect(g).connect(ctx.destination); o.start(t); o.stop(t + length + 0.05);
  },
  chime() { this.tone(880, 0, 0.25); this.tone(1320, 0.12, 0.35); },
  ringOnce() { this.tone(660, 0, 0.35, 0.22); this.tone(880, 0.4, 0.35, 0.22); },
  enabled() { return localStorage.getItem('campus.sound.' + (app.me ? app.me.username : '')) !== 'off'; },
  setEnabled(on) { localStorage.setItem('campus.sound.' + app.me.username, on ? 'on' : 'off'); }
};
document.addEventListener('pointerdown', () => sound.context(), { once: true });

function toast(title, body, onClick) {
  const t = el('div', { class: 'toast', onclick: () => { t.remove(); if (onClick) onClick(); } }, el('b', {}, title), body);
  $('toasts').append(t);
  setTimeout(() => t.remove(), 6000);
}
function notify(title, body, onClick) {
  toast(title, body, onClick);
  if (document.hidden && 'Notification' in window && Notification.permission === 'granted') {
    try { const n = new Notification(title, { body, icon: 'icon.svg', tag: 'campus' }); n.onclick = () => { window.focus(); n.close(); if (onClick) onClick(); }; } catch (e) {   }
  }
}

const app = {
  me: null, password: null, wasWaiting: false, retry: null, keepAlive: null,

  ready: false, busy: false,

  start() {
    $('login-form').addEventListener('submit', e => { e.preventDefault(); this.login(); });
    $('register-form').addEventListener('submit', e => { e.preventDefault(); this.register(); });
    $('show-register').addEventListener('click', () => this.page('create'));
    $('show-login').addEventListener('click', () => this.page('signin'));
    $('show-pass').addEventListener('change', e => { $('login-pass').type = e.target.checked ? 'text' : 'password'; });
    this.state('wait', 'Looking for the Campus Connect server…');
    this.connect();
  },

  screen(name) { for (const s of ['login', 'app']) show($('screen-' + s), s === name); },

  page(name) {
    const create = name === 'create';
    show($('login-form'), !create); show($('register-form'), create);
    this.error('login-error', ''); this.error('register-error', '');
    if (create) { if (!$('reg-user').value.trim()) $('reg-user').value = $('login-user').value.trim(); $('reg-first').focus(); }
    else $('login-user').focus();
  },

  error(id, text) {
    const box = $(id);
    box.querySelector('span').textContent = text;
    show(box, !!text);
  },

  state(kind, text, note = '') {
    this.screen('login');
    $('conn-line').className = 'state ' + (kind || '');
    $('conn-text').textContent = text;
    $('login-note').textContent = note; show($('login-note'), !!note);
    show($('approved-banner'), false);
    this.ready = kind === 'ok';
    this.buttons();
    document.title = 'Campus Connect';
  },

  buttons() {
    const off = !this.ready || this.busy;
    $('login-button').disabled = off; $('register-button').disabled = off;
    $('show-register').disabled = !this.ready;
  },


  async connect() {
    clearTimeout(this.retry);
    try {
      await conn.open();
      this.online();
    } catch (e) {
      if (e.denied) this.denied(e);
      else {
        if (!this.me) this.state('', 'Looking for the Campus Connect server…', 'Make sure this computer is on the same Wi-Fi or LAN as the server.');
        else this.reconnecting();
        this.retry = setTimeout(() => this.connect(), 3000);
      }
    }
  },

  denied(d) {
    conn.close();
    main.stop(); calls.reset(true);
    if (d.denied === 'DELETED') {
      // The administrator deleted this account: sign out and show the sign-in form again (this computer stays approved).
      this.me = null; this.password = null;
      this.screen('login'); this.page('signin');
      $('login-user').value = '';
      this.error('login-error', d.message);
      this.retry = setTimeout(() => this.connect(), 1500);
      return;
    }
    const blocked = d.denied === 'BLOCKED';
    this.wasWaiting = true;
    this.me = null; this.password = null;
    const ip = d.ip ? 'This computer: ' + d.ip + '. ' : '';
    this.state(blocked ? 'bad' : 'wait',
      blocked ? 'This computer is blocked by the administrator' : 'Waiting for administrator approval',
      ip + (blocked ? 'Ask the administrator to unblock it.' : 'Keep this page open: sign-in opens by itself once the administrator approves this computer.'));
    this.retry = setTimeout(() => this.connect(), blocked ? 10000 : 2000);
  },

  online() {
    clearInterval(this.keepAlive);
    this.keepAlive = setInterval(() => conn.request('PING').catch(() => {}), 15000);
    if (this.me && this.password) { this.signIn(this.me.username, this.password, null, true); return; }
    const approvedNow = this.wasWaiting;
    this.wasWaiting = false;
    this.state('ok', approvedNow ? 'Approved! Sign in or create an account.' : 'Connected to the Campus Connect server');
    show($('approved-banner'), approvedNow);
    if (approvedNow) {
      sound.chime();
      notify('Campus Connect', 'This computer has been approved. Sign in or create an account.');
      let flash = 0; const t = setInterval(() => { document.title = (++flash % 2) ? '✓ Approved – Campus Connect' : 'Campus Connect'; if (flash > 10) { clearInterval(t); document.title = 'Campus Connect'; } }, 800);
    }
    if (!$('register-form').classList.contains('hidden')) $('reg-first').focus(); else $('login-user').focus();
  },

  reconnecting() {
    connState(false, 'Reconnecting…');
  },

  lost() {
    clearInterval(this.keepAlive);
    if (this.me) { this.reconnecting(); }
    else this.state('', 'Connection to the server was lost. Reconnecting…');
    this.retry = setTimeout(() => this.connect(), 1500);
  },

  askNotifications() {
    if ('Notification' in window && Notification.permission === 'default') Notification.requestPermission().catch(() => {});
  },

  login() {
    const u = $('login-user').value.trim(), p = $('login-pass').value;
    if (!this.ready) return;
    if (!u || !p) { this.error('login-error', 'Enter your username and password.'); (u ? $('login-pass') : $('login-user')).focus(); return; }
    this.askNotifications(); sound.context();
    this.signIn(u, p, null, false);
  },

  register() {
    if (!this.ready) return;
    const first = $('reg-first').value.trim().replace(/\s+/g, ' '), last = $('reg-last').value.trim().replace(/\s+/g, ' ');
    const name = (first + ' ' + last).trim(), u = $('reg-user').value.trim(), role = $('reg-role').value;
    const p = $('reg-pass').value, p2 = $('reg-pass2').value;
    const [problem, field] = !first ? ['Enter your first name.', 'reg-first']
      : !last ? ['Enter your last name.', 'reg-last']
      : !/^[A-Za-z0-9._-]{3,60}$/.test(u) ? ['The username must have 3 to 60 letters, digits, dots, dashes or underscores, with no spaces.', 'reg-user']
      : p.length < 8 ? ['The password must have at least 8 characters.', 'reg-pass']
      : p !== p2 ? ['The two passwords are different.', 'reg-pass2'] : ['', null];
    this.error('register-error', problem);
    if (problem) { $(field).focus(); return; }
    this.askNotifications(); sound.context();
    this.signIn(u, p, [u, name, role, p], false);
  },

  async signIn(username, password, registration, silent) {
    const error = registration ? 'register-error' : 'login-error';
    this.busy = true; this.buttons(); this.error(error, '');
    try {
      if (registration) await conn.request('REGISTER', ...registration);
      const r = (await conn.request('LOGIN', username, password))[0];
      this.me = { id: Number(r[0]), name: r[1], role: r[2], username: r[3] };
      this.password = password;
      $('login-pass').value = ''; $('reg-pass').value = ''; $('reg-pass2').value = '';
      main.start();
    } catch (e) {
      if (e.denied || e.offline) return;
      if (silent) { this.me = null; this.password = null; this.state('ok', 'Connected to the Campus Connect server'); this.page('signin'); this.error('login-error', 'Please sign in again.'); }
      else {
        this.error(error, registration ? e.message : (/password/i.test(e.message) ? 'Incorrect username or password.' : e.message));
        if (registration && /already taken/.test(e.message)) $('reg-user').focus();
      }
    } finally { this.busy = false; this.buttons(); }
  },

  signOut() {
    this.me = null; this.password = null;
    main.stop(); calls.reset(true);
    conn.close();
    this.connect();
  },

  changed() { if (this.me) main.changedSoon(); }
};

const main = {
  people: [], groups: [], inbox: [], sent: [], target: null, page: 'chats', mailBox: 'INBOX',
  history: new Map(), images: new Map(), known: new Map(), readSent: new Set(),
  refreshing: false, again: false, timer: null, soon: null, lastSignature: '',

  start() {
    app.screen('app');
    $('me-name').textContent = ', ' + app.me.name.trim().split(/\s+/)[0];
    const me = $('me-avatar'); me.className = 'rail-me avatar ' + tone(app.me.name); me.textContent = initials(app.me.name);
    me.title = `${app.me.name} (@${app.me.username}) · ${app.me.role}`;
    connState(true, 'Connected to the campus network');
    this.listShown = false;
    $('admin-note').textContent = app.me.role === 'Admin' ? 'Approving and blocking computers is done on the Admin page of the Campus Connect app on the server computer.' : '';
    this.updateSoundButton();
    if (!this.wired) this.wire();
    clearInterval(this.timer);
    this.timer = setInterval(() => this.refresh(), 3000);
    this.refresh();
  },

  stop() { clearInterval(this.timer); clearTimeout(this.soon); },

  wire() {
    this.wired = true;
    $('logout').onclick = () => app.signOut();
    $('sound-toggle').onclick = () => { sound.setEnabled(!sound.enabled()); this.updateSoundButton(); if (sound.enabled()) sound.chime(); };
    $('tab-chats').onclick = () => this.showPage('chats');
    $('tab-mail').onclick = () => this.showPage('mail');
    $('search').oninput = () => this.renderLists();
    $('new-group').onclick = () => this.newGroup();
    $('back').onclick = () => { this.target = null; this.openTarget(null); };
    $('members').onclick = () => this.members();
    $('call-voice').onclick = () => calls.start(this.target, 'VOICE');
    $('call-video').onclick = () => calls.start(this.target, 'VIDEO');
    $('composer').addEventListener('submit', e => { e.preventDefault(); this.sendText(); });
    $('text').addEventListener('keydown', e => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); this.sendText(); } });
    $('text').addEventListener('input', () => { const t = $('text'); t.style.height = 'auto'; t.style.height = Math.min(140, t.scrollHeight) + 'px'; });
    $('photo').onchange = () => { const f = $('photo').files[0]; $('photo').value = ''; if (f) this.sendPhoto(f); };
    $('compose').onclick = () => this.compose();
    $('mail-box').onchange = () => { this.mailBox = $('mail-box').value; this.refresh(); };
    document.addEventListener('visibilitychange', () => { if (!document.hidden) { this.ackVisible(); document.title = 'Campus Connect'; } });
    window.addEventListener('focus', () => this.ackVisible());
  },

  updateSoundButton() {
    const on = sound.enabled(), b = $('sound-toggle');
    b.replaceChildren(icon(on ? 'i-bell' : 'i-bell-off'));
    b.title = on ? 'Sound for new messages is on (click to turn off)' : 'Sound for new messages is off (click to turn on)';
  },

  showPage(p) {
    this.page = p;
    $('tab-chats').classList.toggle('active', p === 'chats'); $('tab-mail').classList.toggle('active', p === 'mail');
    if (p === 'mail') { show($('chat-empty'), false); }
    show($('side-chats'), p === 'chats'); show($('side-mail'), p === 'mail');
    if (p === 'mail') { show($('chat'), false); show($('chat-empty'), false); show($('mail-view')); this.renderMailList(); if (!$('mail-view').childElementCount) $('mail-view').replaceChildren(el('div', { class: 'empty' }, 'Select an email, or write a new one.')); }
    else { show($('mail-view'), false); this.openTarget(this.target); }
    this.refresh();
  },

  changedSoon() { clearTimeout(this.soon); this.soon = setTimeout(() => this.refresh(), 100); },

  async refresh() {
    if (!app.me || !conn.online) return;
    if (this.refreshing) { this.again = true; return; }
    this.refreshing = true;
    try {
      const pending = await conn.request('PENDING');
      if (pending.length) await conn.requestRows('DELIVERED', pending.map(r => [r[0]]));
      const [people, groups, inbox] = await Promise.all([conn.request('CONTACTS'), conn.request('GROUPS'), conn.request('INBOX')]);
      this.people = people; this.groups = groups; this.inbox = inbox;
      if (this.page === 'mail' && this.mailBox === 'SENT') this.sent = await conn.request('SENT');
      const t = this.target;
      if (t) {
        const exists = (t.group ? groups : people).some(r => r[0] === t.id);
        if (exists) this.merge(t, await conn.request('HISTORY', t.group ? 'G' : 'P', t.id, MAX_ID, String(this.known.get(this.key(t)) || 0)));
      }
      this.renderLists();
      if (this.page === 'mail') this.renderMailList();
      if (t && t === this.target) this.renderHistory();
      if (pending.length) this.arrived(pending);
      connState(true, 'Connected to the campus network');
    } catch (e) {
      if (!e.offline && !e.denied) connState(false, 'A request failed: retrying');
    } finally {
      this.refreshing = false;
      if (this.again) { this.again = false; this.changedSoon(); }
    }
  },

  key(t) { return (t.group ? 'G' : 'P') + t.id; },

  merge(t, rows) {
    const k = this.key(t);
    if (!this.history.has(k)) this.history.set(k, new Map());
    const h = this.history.get(k);
    let max = this.known.get(k) || 0;
    for (const r of rows) {
      const id = Number(r[0]);
      if (r[5]) this.images.set(id, this.dataUrl(r[5]));
      h.set(id, r);
      if (id > max) max = id;
    }
    this.known.set(k, max);
  },

  dataUrl(b64) {
    const type = b64.startsWith('/9j/') ? 'jpeg' : b64.startsWith('iVBOR') ? 'png' : b64.startsWith('R0lG') ? 'gif' : b64.startsWith('Qk') ? 'bmp' : 'jpeg';
    return `data:image/${type};base64,${b64}`;
  },

  arrived(rows) {
    const last = rows[rows.length - 1];
    const group = last[5] !== '';
    const t = { group, id: group ? last[5] : last[1], name: group ? last[6] : last[2] };
    const viewing = !document.hidden && document.hasFocus() && this.page === 'chats' && this.target && this.key(this.target) === this.key(t);
    if (sound.enabled()) sound.chime();
    if (viewing) return;
    const text = last[3].trim() ? last[3] : '[Photo] ' + last[4];
    const heading = rows.length === 1 ? (group ? `${last[2]} in ${last[6]}` : last[2]) : `${rows.length} new messages`;
    notify(heading, (rows.length > 1 || group ? last[2] + ': ' : '') + text, () => { this.showPage('chats'); this.openTarget(t); });
    if (document.hidden) document.title = '(' + rows.length + ') Campus Connect';
  },

  renderLists() {
    const q = $('search').value.trim().toLowerCase();
    const match = s => !q || s.toLowerCase().includes(q);
    const groupItems = this.groups.filter(g => match(g[1])).map(g => this.item({ group: true, id: g[0], name: g[1] }, 'Group · ' + g[3] + ' members', Number(g[4]), null));
    const peopleItems = this.people.filter(p => match(p[1]) || match(p[3])).sort((a, b) => (b[6] - a[6]) || a[1].localeCompare(b[1]))
      .map(p => this.item({ group: false, id: p[0], name: p[1] }, (p[6] === '1' ? 'online · ' : p[5] ? 'last seen ' + p[5] + ' · ' : '') + p[2], Number(p[4]), p[6] === '1'));
    // The first time the lists fill, their rows glide in one after another.
    const enter = !this.listShown && (groupItems.length + peopleItems.length) > 0;
    if (enter) { this.listShown = true; [...groupItems, ...peopleItems].forEach((n, i) => n.style.setProperty('--i', Math.min(i, 12))); }
    for (const id of ['group-list', 'people-list']) $(id).classList.toggle('enter', enter);
    $('group-list').replaceChildren(...(groupItems.length ? groupItems : [el('div', { class: 'muted small' }, q ? 'No matching groups' : 'No groups yet')]));
    $('people-list').replaceChildren(...(peopleItems.length ? peopleItems : [el('div', { class: 'muted small' }, q ? 'Nobody found' : 'No other users yet')]));
    const unread = this.people.reduce((n, p) => n + Number(p[4]), 0) + this.groups.reduce((n, g) => n + Number(g[4]), 0);
    const unreadMail = this.inbox.filter(m => m[4] === '0').length;
    for (const [id, n] of [['tab-chats', unread], ['tab-mail', unreadMail]]) {
      const b = $(id).querySelector('.rbadge');
      if (String(n) !== b.textContent || b.classList.contains('hidden') !== !n) { b.textContent = n || ''; show(b, n > 0); }
    }
  },

  item(t, info, unread, online) {
    const active = this.target && this.key(this.target) === this.key(t);
    return el('div', { class: 'item' + (active ? ' active' : '') + (unread ? ' unread' : ''), onclick: () => this.openTarget(t) },
      avatar(t.name, t.group, online),
      el('div', { class: 'who' }, el('div', { class: 'name' }, t.name), el('div', { class: 'info' + (online ? ' on' : '') }, info)),
      unread ? el('span', { class: 'badge' }, unread) : null);
  },

  openTarget(t) {
    this.target = t;
    document.querySelector('.body').classList.toggle('chatting', !!t);
    show($('mail-view'), false);
    show($('chat-empty'), !t); show($('chat'), !!t);
    this.lastSignature = '';
    if (!t) { this.renderLists(); return; }
    $('chat-title').textContent = t.name;
    const g = t.group ? this.groups.find(r => r[0] === t.id) : null, p = t.group ? null : this.people.find(r => r[0] === t.id);
    $('chat-sub').textContent = g ? g[3] + ' members' : p ? (p[6] === '1' ? 'online · ' : p[5] ? 'last seen ' + p[5] + ' · ' : '') + p[2] : '';
    $('chat-sub').classList.toggle('on', !!(p && p[6] === '1'));
    $('chat-avatar').replaceWith(Object.assign(avatar(t.name, t.group, null), { id: 'chat-avatar' }));
    show($('members'), t.group);
    this.renderLists();
    this.renderHistory();
    this.refresh();
    if (matchMedia('(min-width: 761px)').matches) $('text').focus();
  },

  renderHistory() {
    const t = this.target; if (!t) return;
    const h = this.history.get(this.key(t)) || new Map();
    const rows = [...h.values()].sort((a, b) => a[0] - b[0]).slice(-200);
    const signature = rows.map(r => r[0] + r[7] + (this.images.has(Number(r[0])) ? 'i' : '')).join(',');
    if (signature === this.lastSignature) { this.ackVisible(); return; }
    this.lastSignature = signature;
    const box = $('messages');
    const atBottom = box.scrollHeight - box.scrollTop - box.clientHeight < 80;
    const opened = box.dataset.opened === this.key(t), seen = opened ? (this.seenIds || new Set()) : null;
    let previous = null;
    const nodes = rows.map(r => {
      const n = this.message(r, t, r[1] !== previous, seen && !seen.has(r[0]));
      previous = r[1];
      return n;
    });
    this.seenIds = new Set(rows.map(r => r[0]));
    box.replaceChildren(el('div', { class: 'notice' }, icon('i-lock'), rows.length ? 'Messages stay on your campus server, on your own network.' : 'No messages yet. Say hello to start the conversation.'), ...nodes);
    if (atBottom || !opened) { box.scrollTop = box.scrollHeight; box.dataset.opened = this.key(t); }
    this.ackVisible();
  },

  message(r, t, tail, fresh) {
    const mine = Number(r[1]) === app.me.id;
    const image = this.images.get(Number(r[0]));
    const tick = mine ? icon(r[7] === 'sent' ? 'i-check' : 'i-checks', r[7] === 'read' ? 'read' : '') : null;
    if (tick) tick.append(Object.assign(document.createElementNS('http://www.w3.org/2000/svg', 'title'), { textContent: r[7] }));
    const colours = ['#dc2626', '#059669', '#0284c7', '#d97706', '#7c3aed', '#db2777'];
    return el('div', { class: 'msg' + (mine ? ' mine' : '') + (tail ? ' tail' : '') + (fresh ? ' new' : '') },
      t.group && !mine && tail ? el('div', { class: 'from', style: 'color:' + colours[Number(tone(r[2]).slice(1))] }, r[2]) : null,
      r[4] ? (image ? el('img', { src: image, alt: r[4], onclick: () => this.viewImage(image, r[4]), onload: () => { const b = $('messages'); if (b.scrollHeight - b.scrollTop - b.clientHeight < 400) b.scrollTop = b.scrollHeight; } }) : el('div', { class: 'muted small' }, '[Photo] ' + r[4])) : null,
      r[3] ? r[3] : null,
      el('span', { class: 'meta', title: r[6] }, r[6].replace(/^\d{2} \w{3} /, ''), tick));
  },

  viewImage(src, name) {
    modal.open(el('div', {}, el('img', { src, alt: name, style: 'max-width:100%;border-radius:12px' }),
      el('div', { class: 'actions' }, el('a', { href: src, download: name, class: 'link' }, 'Save photo'), el('button', { class: 'secondary', onclick: () => modal.close() }, 'Close'))));
  },

  ackVisible() {
    const t = this.target;
    if (!t || !app.me || document.hidden || this.page !== 'chats' || $('chat').classList.contains('hidden')) return;
    const h = this.history.get(this.key(t)); if (!h) return;
    const ids = [...h.values()].filter(r => Number(r[1]) !== app.me.id && r[8] === '0' && !this.readSent.has(r[0])).map(r => r[0]);
    if (!ids.length) return;
    ids.forEach(id => this.readSent.add(id));
    conn.requestRows('READ', ids.map(id => [id])).catch(() => ids.forEach(id => this.readSent.delete(id)));
  },

  async sendText() {
    const t = this.target, box = $('text'), body = box.value.trim();
    if (!t || !body) return;
    box.value = ''; box.style.height = 'auto';
    try { await conn.request('SEND', t.group ? 'G' : 'P', t.id, body, '', ''); this.refresh(); }
    catch (e) { box.value = body; toast('Message not sent', e.message); }
  },

  async sendPhoto(file) {
    const t = this.target; if (!t) return;
    try {
      const { name, base64 } = await photoForUpload(file);
      await conn.request('SEND', t.group ? 'G' : 'P', t.id, $('text').value.trim(), name, base64);
      $('text').value = '';
      this.refresh();
    } catch (e) { toast('Photo not sent', e.message); }
  },

  newGroup() {
    const name = el('input', { maxlength: 100, placeholder: 'Group name' });
    const checks = this.people.map(p => el('label', {}, el('input', { type: 'checkbox', value: p[0] }), p[1] + ' (' + p[2] + ')'));
    const error = el('p', { class: 'error' });
    modal.open(el('div', {}, el('h2', {}, 'New group'), el('label', {}, 'Name', name), el('label', {}, 'Members'),
      el('div', { class: 'checks' }, checks.length ? checks : el('span', { class: 'muted' }, 'No other users yet')), error,
      el('div', { class: 'actions' },
        el('button', { class: 'secondary', onclick: () => modal.close() }, 'Cancel'),
        el('button', { class: 'primary', onclick: async () => {
          const members = checks.map(c => c.querySelector('input')).filter(i => i.checked).map(i => i.value);
          if (!name.value.trim()) { error.textContent = 'Enter a group name.'; return; }
          try {
            const id = (await conn.request('CREATE_GROUP', name.value.trim(), ...members))[0][0];
            modal.close(); await this.refresh();
            this.openTarget({ group: true, id, name: name.value.trim() });
          } catch (e) { error.textContent = e.message; }
        } }, 'Create'))));
    name.focus();
  },

  async members() {
    const t = this.target; if (!t || !t.group) return;
    const g = this.groups.find(r => r[0] === t.id);
    const owner = g && Number(g[2]) === app.me.id;
    const error = el('p', { class: 'error' });
    const render = async () => {
      let rows;
      try { rows = await conn.request('MEMBERS', t.id); } catch (e) { error.textContent = e.message; return; }
      const ids = new Set(rows.map(r => r[0]));
      const list = rows.map(r => el('div', { class: 'item' }, el('div', { class: 'avatar' }, initial(r[1])),
        el('div', { class: 'who' }, el('div', { class: 'name' }, r[1]), el('div', { class: 'info' }, r[2] + (g && r[0] === g[2] ? ' · owner' : ''))),
        owner && r[0] !== g[2] ? el('button', { class: 'secondary small', onclick: () => change('REMOVE_MEMBER', r[0]) }, 'Remove') : null));
      const others = this.people.filter(p => !ids.has(p[0]));
      const pick = el('select', {}, others.map(p => el('option', { value: p[0] }, p[1])));
      modal.open(el('div', {}, el('h2', {}, t.name), el('div', { class: 'list' }, list), error,
        owner && others.length ? el('div', { class: 'row' }, pick, el('button', { class: 'primary small', onclick: () => change('ADD_MEMBER', pick.value) }, 'Add')) : null,
        el('div', { class: 'actions' }, el('button', { class: 'secondary', onclick: () => modal.close() }, 'Close'))));
    };
    const change = async (action, user) => { try { await conn.request(action, t.id, user); render(); this.refresh(); } catch (e) { error.textContent = e.message; } };
    render();
  },

  renderMailList() {
    const rows = this.mailBox === 'SENT' ? this.sent : this.inbox;
    $('mail-list').replaceChildren(...(rows.length ? rows.map(m => el('div', { class: 'item', onclick: () => this.openMail(m[0]) },
      avatar(m[1], false, null),
      el('div', { class: 'who' }, el('div', { class: 'name', style: this.mailBox === 'INBOX' && m[4] === '0' ? '' : 'font-weight:500' }, m[2] || '(no subject)'),
        el('div', { class: 'info' }, (this.mailBox === 'SENT' ? 'To ' : '') + m[1] + ' · ' + m[3])),
      this.mailBox === 'INBOX' && m[4] === '0' ? el('span', { class: 'badge' }, 'new') : null))
      : [el('div', { class: 'muted small' }, 'No emails')]));
  },

  async openMail(id) {
    try {
      const m = (await conn.request('OPEN_EMAIL', id))[0];
      $('mail-view').replaceChildren(el('div', { class: 'card' }, el('button', { class: 'secondary small mobile-only', onclick: () => document.querySelector('.body').classList.remove('chatting') }, '← Back'), el('h2', {}, m[2] || '(no subject)'),
        el('div', { class: 'muted small' }, `From ${m[0]} to ${m[1]} · ${m[4]}`), el('div', { class: 'mail-body' }, m[3])));
      document.querySelector('.body').classList.add('chatting');
      this.refresh();
    } catch (e) { toast('Email', e.message); }
  },

  compose() {
    const to = el('select', {}, this.people.map(p => el('option', { value: p[0] }, p[1] + ' (' + p[3] + ')')));
    const subject = el('input', { maxlength: 200 }), body = el('textarea', { rows: 8, maxlength: 10000 }), error = el('p', { class: 'error' });
    modal.open(el('div', {}, el('h2', {}, 'Write email'), el('label', {}, 'To', to), el('label', {}, 'Subject', subject), el('label', {}, 'Message', body), error,
      el('div', { class: 'actions' }, el('button', { class: 'secondary', onclick: () => modal.close() }, 'Cancel'),
        el('button', { class: 'primary', onclick: async () => {
          if (!to.value) { error.textContent = 'There is nobody to write to yet.'; return; }
          try { await conn.request('SEND_EMAIL', to.value, subject.value.trim(), body.value); modal.close(); toast('Email sent', subject.value.trim() || '(no subject)'); this.refresh(); }
          catch (e) { error.textContent = e.message; }
        } }, 'Send'))));
  }
};

const modal = {
  open(content) { $('modal-body').replaceChildren(content); show($('modal')); },
  close() { show($('modal'), false); $('modal-body').replaceChildren(); }
};
$('modal').addEventListener('click', e => { if (e.target === $('modal')) modal.close(); });

async function photoForUpload(file) {
  if (!file.type.startsWith('image/')) throw new Error('Choose a photo (image file).');
  const readable = ['image/jpeg', 'image/png', 'image/gif', 'image/bmp'].includes(file.type);
  if (readable && file.size <= 740_000) return { name: file.name.slice(-150), base64: await toBase64(file) };
  const bitmap = await new Promise((resolve, reject) => {
    const img = new Image(); img.onload = () => resolve(img); img.onerror = () => reject(new Error('This image cannot be opened.'));
    img.src = URL.createObjectURL(file);
  });
  for (const [size, quality] of [[1600, 0.85], [1280, 0.8], [1024, 0.75], [800, 0.7]]) {
    const scale = Math.min(1, size / Math.max(bitmap.naturalWidth, bitmap.naturalHeight));
    const c = document.createElement('canvas');
    c.width = Math.max(1, Math.round(bitmap.naturalWidth * scale)); c.height = Math.max(1, Math.round(bitmap.naturalHeight * scale));
    const g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height); g.drawImage(bitmap, 0, 0, c.width, c.height);
    const blob = await new Promise(r => c.toBlob(r, 'image/jpeg', quality));
    if (blob && blob.size <= 740_000) return { name: file.name.replace(/\.[^.]*$/, '').slice(0, 140) + '.jpg', base64: await toBase64(blob) };
  }
  throw new Error('The photo is too large.');
}
function toBase64(blob) {
  return new Promise((resolve, reject) => {
    const r = new FileReader(); r.onload = () => resolve(String(r.result).split(',')[1]); r.onerror = () => reject(new Error('Cannot read the file')); r.readAsDataURL(blob);
  });
}

const calls = {
  id: '', mode: '', name: '', active: false, muted: false, ring: null,
  mic: null, micNode: null, cam: null, camTimer: null, players: new Map(), frames: new Map(), watchdog: null,

  async start(t, mode) {
    if (!t) return;
    if (this.id) { toast('Call', 'You are already in a call.'); return; }
    sound.context();
    try { await conn.request('CALL_START', t.group ? 'G' : 'P', t.id, mode); }
    catch (e) { toast('Call not started', e.message); }
  },

  event(a) {
    const [action, call] = a;
    if (action === 'INCOMING' || action === 'OUTGOING') {
      if (this.id && this.id !== call) return;
      this.id = call; this.mode = a[2]; this.name = a[3];
      this.show(action === 'INCOMING');
      return;
    }
    if (call !== this.id) return;
    switch (action) {
      case 'ACCEPTED': this.stopRing(); this.connect(); break;
      case 'PARTICIPANTS': { const n = Number(a[2]); if (n >= 2) this.connect(); $('call-status').textContent = n + ' participants · ' + (n >= 2 ? 'Connected' : 'Waiting for participants'); break; }
      case 'NOTICE': $('call-detail').textContent = a[2]; break;
      case 'LEFT': this.removeTile(a[2]); this.players.delete(a[2]); break;
      case 'ENDED': { const reason = a[2]; this.reset(); toast('Call ended', reason); break; }
    }
  },

  show(incoming) {
    show($('call'));
    $('call-name').textContent = this.name;
    $('call-status').textContent = incoming ? `Incoming ${this.mode.toLowerCase()} call` : 'Calling…';
    $('call-detail').textContent = incoming ? 'Accept or decline this call' : 'Waiting for the other participants to answer';
    $('call-tiles').replaceChildren(el('div', { class: 'ringing' }, initial(this.name)));
    if (incoming) {
      const yes = el('button', { class: 'good', onclick: () => { yes.disabled = no.disabled = true; this.stopRing(); conn.request('CALL_ANSWER', this.id, 'YES').catch(e => toast('Call', e.message)); } }, 'Accept');
      const no = el('button', { class: 'danger', onclick: () => { this.stopRing(); conn.request('CALL_ANSWER', this.id, 'NO').catch(() => {}); } }, 'Decline');
      $('call-actions').replaceChildren(yes, no);
      this.stopRing(); sound.ringOnce(); this.ring = setInterval(() => sound.ringOnce(), 2000);
      notify('Incoming ' + this.mode.toLowerCase() + ' call', this.name, () => window.focus());
    } else this.controls();
  },

  controls() {
    const buttons = [el('button', { class: 'secondary', disabled: !this.active, onclick: e => { this.muted = !this.muted; e.target.textContent = this.muted ? 'Unmute mic' : 'Mute mic'; } }, this.muted ? 'Unmute mic' : 'Mute mic')];
    if (this.mode === 'VIDEO') buttons.push(el('button', { class: 'secondary', disabled: !this.active, onclick: e => this.toggleCamera(e.target) }, this.cam ? 'Stop camera' : 'Start camera'));
    buttons.push(el('button', { class: 'danger', onclick: () => this.end() }, 'End call'));
    $('call-actions').replaceChildren(...buttons);
  },

  async connect() {
    if (this.active) return;
    this.active = true; this.stopRing();
    $('call-status').textContent = 'Connected · ' + this.mode.toLowerCase() + ' call';
    $('call-detail').textContent = this.mode === 'VIDEO' ? 'Click Start camera to share video' : 'Microphone is on · use headphones to avoid echo';
    $('call-tiles').replaceChildren();
    if (this.mode !== 'VIDEO') $('call-tiles').append(el('div', { class: 'ringing', style: 'animation:none' }, initial(this.name)));
    this.controls();
    this.watchdog = setInterval(() => { const now = Date.now(); for (const [who, t] of this.frames) if (now - t > 3000) this.removeTile(who); }, 1000);
    if (!mediaAllowed()) { this.insecure(); return; }
    try {
      const ctx = sound.context();
      this.mic = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true }, video: false });
      if (!this.active) { this.mic.getTracks().forEach(t => t.stop()); this.mic = null; return; }
      const source = ctx.createMediaStreamSource(this.mic);
      const node = ctx.createScriptProcessor(2048, 1, 1), silent = ctx.createGain();
      silent.gain.value = 0;
      const ratio = ctx.sampleRate / 16000;
      node.onaudioprocess = e => {
        if (!this.active || this.muted) return;
        const input = e.inputBuffer.getChannelData(0), n = Math.floor(input.length / ratio), pcm = new Int16Array(n);
        for (let i = 0; i < n; i++) {
          const from = Math.floor(i * ratio), to = Math.min(input.length, Math.floor((i + 1) * ratio)); let sum = 0;
          for (let j = from; j < to; j++) sum += input[j];
          const v = Math.max(-1, Math.min(1, sum / Math.max(1, to - from)));
          pcm[i] = v < 0 ? v * 0x8000 : v * 0x7fff;
        }
        const bytes = new Uint8Array(pcm.buffer);
        for (let o = 0; o < bytes.length; o += 3200) conn.send('CALL_MEDIA', this.id, 'AUDIO', bytesToBase64(bytes.subarray(o, Math.min(bytes.length, o + 3200))));
      };
      source.connect(node); node.connect(silent); silent.connect(ctx.destination);
      this.micNode = { source, node, silent };
    } catch (e) {
      $('call-detail').textContent = 'Microphone unavailable: ' + (e.message || e.name) + '. You can still hear the others.';
    }
  },

  media(a) {
    if (a.length !== 4 || !this.active || a[0] !== this.id) return;
    const [, , kind, data] = a, from = a[1];
    if (kind === 'AUDIO') this.play(from, data);
    else if (kind === 'VIDEO') this.frame(from, 'data:image/jpeg;base64,' + data, 'Participant');
    else if (kind === 'CAMERA_OFF') this.removeTile(from);
  },

  play(from, b64) {
    const ctx = sound.context(); if (!ctx) return;
    const bytes = base64ToBytes(b64); if (bytes.length < 2 || bytes.length % 2) return;
    const dv = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength), n = bytes.length / 2;
    const buffer = ctx.createBuffer(1, n, 16000), ch = buffer.getChannelData(0);
    for (let i = 0; i < n; i++) ch[i] = dv.getInt16(i * 2, true) / 32768;
    const src = ctx.createBufferSource(); src.buffer = buffer; src.connect(ctx.destination);
    let at = this.players.get(from) || 0;
    if (at < ctx.currentTime + 0.02 || at > ctx.currentTime + 0.5) at = ctx.currentTime + 0.08;
    src.start(at);
    this.players.set(from, at + buffer.duration);
  },

  frame(who, src, label) {
    let tile = $('call-tiles').querySelector(`[data-who="${CSS.escape(String(who))}"]`);
    if (!tile) {
      const ringing = $('call-tiles').querySelector('.ringing'); if (ringing) ringing.remove();
      tile = el('div', { class: 'tile', 'data-who': who }, el('img', { alt: label }), el('span', {}, label));
      $('call-tiles').append(tile);
    }
    tile.querySelector('img').src = src;
    this.frames.set(String(who), Date.now());
  },

  removeTile(who) {
    const tile = $('call-tiles').querySelector(`[data-who="${CSS.escape(String(who))}"]`);
    if (tile) tile.remove();
    this.frames.delete(String(who));
  },

  insecure() {
    $('call-detail').replaceChildren('You can hear the others. To use your microphone and camera, open the secure address ',
      el('a', { href: secureAddress(), target: '_blank', rel: 'noopener' }, secureAddress()),
      ' (first time: click Advanced, then Continue) and sign in there.');
  },

  async toggleCamera(button) {
    if (!this.cam && !mediaAllowed()) { this.insecure(); return; }
    if (this.cam) { this.stopCamera(true); button.textContent = 'Start camera'; $('call-detail').textContent = 'Camera off'; return; }
    try {
      this.cam = await navigator.mediaDevices.getUserMedia({ video: { width: { ideal: 320 }, height: { ideal: 240 } }, audio: false });
      const video = el('video', { autoplay: true, muted: true, playsinline: true }); video.muted = true; video.srcObject = this.cam; await video.play();
      const canvas = document.createElement('canvas'); canvas.width = 320; canvas.height = 240;
      button.textContent = 'Stop camera'; $('call-detail').textContent = 'Camera on';
      let busy = false;
      this.camTimer = setInterval(() => {
        if (busy || !this.cam || video.readyState < 2) return;
        busy = true;
        canvas.getContext('2d').drawImage(video, 0, 0, 320, 240);
        canvas.toBlob(async blob => {
          try {
            if (blob && blob.size <= 120_000 && this.active) {
              const b64 = await toBase64(blob);
              conn.send('CALL_MEDIA', this.id, 'VIDEO', b64);
              this.frame(app.me.id, 'data:image/jpeg;base64,' + b64, 'You');
            }
          } finally { busy = false; }
        }, 'image/jpeg', 0.65);
      }, 160);
    } catch (e) {
      this.cam = null;
      $('call-detail').textContent = 'Camera unavailable: ' + (e.message || e.name);
    }
  },

  stopCamera(tell) {
    clearInterval(this.camTimer); this.camTimer = null;
    if (this.cam) this.cam.getTracks().forEach(t => t.stop());
    this.cam = null;
    if (app.me) this.removeTile(app.me.id);
    if (tell && this.id) conn.send('CALL_MEDIA', this.id, 'CAMERA_OFF', 'AQ==');
  },

  end() { if (this.id) { this.stopRing(); conn.request('CALL_END', this.id).catch(() => this.reset()); } },
  stopRing() { clearInterval(this.ring); this.ring = null; },

  reset(silent) {
    this.stopRing(); this.stopCamera(false);
    clearInterval(this.watchdog);
    if (this.micNode) { try { this.micNode.source.disconnect(); this.micNode.node.disconnect(); this.micNode.silent.disconnect(); } catch (e) {   } this.micNode = null; }
    if (this.mic) this.mic.getTracks().forEach(t => t.stop());
    this.mic = null; this.active = false; this.muted = false; this.id = ''; this.players.clear(); this.frames.clear();
    show($('call'), false); $('call-tiles').replaceChildren();
  }
};

function bytesToBase64(bytes) {
  let s = ''; for (let i = 0; i < bytes.length; i += 0x8000) s += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
  return btoa(s);
}
function base64ToBytes(b64) {
  const s = atob(b64), out = new Uint8Array(s.length);
  for (let i = 0; i < s.length; i++) out[i] = s.charCodeAt(i);
  return out;
}

window.addEventListener('beforeunload', () => { if (calls.id) conn.send('CALL_END', calls.id); });
app.start();

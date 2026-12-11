'use strict';
// The sign-in picture, drawn exactly like the desktop app's sign-in window (LoginFrame + LoginArt in the Java code):
// the red side with the photo of two laptops, the flag ribbon, the turning sun with birds circling it, messages
// travelling between the laptops through the Wi-Fi hub, and the red wave along the bottom. Same numbers, same motion.
(() => {
  const canvas = document.getElementById('login-art');
  const screen = document.getElementById('screen-login');
  if (!canvas || !screen) return;
  const ctx = canvas.getContext('2d');
  const photo = new Image();
  let photoReady = false, bubble = 'rgb(120,8,10)';
  photo.onload = () => { photoReady = true; bubble = bubbleColor(); still = null; };
  photo.src = 'login-hero.png';

  const PHOTO_W = 1330;
  const LINE = [397, 415, 664, 228, 931, 412];
  const HUB_X = 664, HUB_Y = 326, HUB_R = 80;
  const DOTS = [[289, 505, 310, 505, 330, 505], [1004, 503, 1024, 503, 1044, 503]];
  const SCREENS = [[301, 506], [1029, 503]];
  const TRIP = 2.6, GLOW = [255, 236, 228], GOLD = [255, 214, 64], WHITE = [255, 255, 255];
  const rgba = (c, a = 1) => `rgba(${c[0]},${c[1]},${c[2]},${Math.max(0, Math.min(1, a))})`;
  const frac = v => v - Math.floor(v);

  /** Width of the form side: about half the window, but never too narrow for the form or the picture. */
  const split = w => w < 900 ? w : Math.round(Math.max(Math.min(Math.max(w * 0.475, 540), w - 400), w * 0.4));
  const photoBounds = (pw, ph, iw, ih) => {
    const k = Math.min(pw * 1.12 / iw, ph * 0.86 / ih), dw = iw * k, dh = ih * k;
    return { x: pw / 2 - dw * 0.5, y: ph * 0.53 - dh * 0.444, w: dw, h: dh };
  };
  const sun = (pw, ph) => { const fh = Math.min(ph * 0.30, pw * 0.40), r = fh * 0.21; return [pw - Math.max(r * 1.9, pw * 0.105), fh * 0.27, r]; };

  function bubbleColor() {
    try {
      const c = document.createElement('canvas'); c.width = photo.width; c.height = photo.height;
      const g = c.getContext('2d'); g.drawImage(photo, 0, 0);
      const f = photo.width / PHOTO_W, x = Math.round(DOTS[0][2] * f), y = Math.round((DOTS[0][3] - 20) * f);
      let r = 0, gr = 0, b = 0, n = 0;
      for (let dx = -14; dx <= 14; dx += 2) {
        const p = g.getImageData(Math.max(0, Math.min(photo.width - 1, x + Math.round(dx * f))), y, 1, 1).data;
        r += p[0]; gr += p[1]; b += p[2]; n++;
      }
      return `rgb(${Math.round(r / n)},${Math.round(gr / n)},${Math.round(b / n)})`;
    } catch (e) { return bubble; }
  }
  //inoni

  function glow(g, x, y, r, c, a) {
    if (a <= 0.01 || r <= 0.5) return;
    const grad = g.createRadialGradient(x, y, 0, x, y, r);
    grad.addColorStop(0, rgba(c, a)); grad.addColorStop(0.35, rgba(c, a * 0.45)); grad.addColorStop(1, rgba(c, 0));
    g.fillStyle = grad; g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill();
  }

  // ---- still parts (kept in an off-screen canvas) ----
  function band(g, pw, x0, end, dy = 0) {
    const span = pw - x0;
    g.beginPath();
    g.moveTo(x0 - 4, -2 + dy); g.lineTo(x0, dy);
    g.bezierCurveTo(x0 + span * 0.30, end * 0.55 + dy, x0 + span * 0.62, end * 0.95 + dy, pw + 2, end + dy);
    g.lineTo(pw + 2, -2 + dy); g.closePath();
  }
  function linear(g, x0, y0, x1, y1, stops) {
    const l = g.createLinearGradient(x0, y0, x1, y1);
    stops.forEach(([o, c]) => l.addColorStop(o, rgba(c))); return l;
  }
  function hero(g, pw, ph) {
    const r = Math.max(pw, ph) * 0.95, rg = g.createRadialGradient(pw * 0.5, ph * 0.70, 0, pw * 0.5, ph * 0.70, r);
    [[0, [210, 16, 24]], [0.28, [160, 4, 12]], [0.6, [106, 2, 4]], [1, [70, 1, 1]]].forEach(([o, c]) => rg.addColorStop(o, rgba(c)));
    g.fillStyle = rg; g.fillRect(0, 0, pw, ph);
    if (photoReady) {
      const b = photoBounds(pw, ph, photo.width, photo.height);
      g.imageSmoothingQuality = 'high';
      g.drawImage(photo, Math.round(b.x), Math.round(b.y), Math.round(b.w), Math.round(b.h));
    }
    const fh = Math.min(ph * 0.30, pw * 0.40);
    for (let i = 4; i >= 1; i--) { band(g, pw, pw * 0.255, fh, i * 2.5); g.fillStyle = 'rgba(40,0,0,0.086)'; g.fill(); }
    band(g, pw, pw * 0.255, fh); g.fillStyle = linear(g, pw * 0.3, 0, pw, fh, [[0, [14, 132, 64]], [1, [0, 98, 46]]]); g.fill();
    band(g, pw, pw * 0.29, fh * 0.76); g.fillStyle = linear(g, pw * 0.3, 0, pw, fh * 0.6, [[0, [244, 196, 0]], [0.55, [255, 226, 18]], [1, [250, 208, 0]]]); g.fill();
    band(g, pw, pw * 0.33, fh * 0.50); g.fillStyle = linear(g, pw * 0.33, 0, pw, fh * 0.4, [[0, [0, 96, 186]], [0.5, [8, 146, 232]], [1, [0, 104, 196]]]); g.fill();
    g.save(); band(g, pw, pw * 0.29, fh * 0.76); g.clip();
    band(g, pw, pw * 0.29, fh * 0.50, fh * 0.06); g.lineWidth = fh * 0.05; g.strokeStyle = 'rgba(255,255,210,0.165)'; g.stroke(); g.restore();
  }
  let still = null, stillKey = '';
  function paintStill(w, h, dpr) {
    const key = w + 'x' + h + '@' + dpr + (photoReady ? 'p' : '');
    if (still && stillKey === key) return still;
    still = document.createElement('canvas');
    still.width = Math.ceil(w * dpr); still.height = Math.ceil(h * dpr); stillKey = key;
    const g = still.getContext('2d'); g.scale(dpr, dpr);
    const s = split(w), side = g.createLinearGradient(0, 0, 0, h);
    side.addColorStop(0, '#fcfcfd'); side.addColorStop(1, '#f5f6f9');
    g.fillStyle = side; g.fillRect(0, 0, s, h);
    if (s < w) { g.save(); g.translate(s, 0); g.beginPath(); g.rect(0, 0, w - s, h); g.clip(); hero(g, w - s, h); g.restore(); }
    return still;
  }

  // ---- moving parts ----
  function onLine(u) {
    const a = (1 - u) * (1 - u), b = 2 * (1 - u) * u, c = u * u;
    return [a * LINE[0] + b * LINE[2] + c * LINE[4], a * LINE[1] + b * LINE[3] + c * LINE[5]];
  }
  function network(g, p, t) {
    g.save();
    g.translate(p.x, p.y); const k = p.w / PHOTO_W; g.scale(k, k);
    g.lineWidth = 2.2;
    for (let i = 0; i < 3; i++) {
      const q = frac(t / 4.2 + i / 3), rx = 90 + q * 520, ry = rx * 0.15;
      g.strokeStyle = rgba([255, 150, 140], 0.45 * Math.sin(Math.PI * q));
      g.beginPath(); g.ellipse(HUB_X + 4, 606, rx, ry, 0, 0, Math.PI * 2); g.stroke();
    }
    for (let i = 0; i < 2; i++) {
      const q = frac(t / 1.8 + i / 2), r = HUB_R + q * 58;
      g.lineWidth = 3.2 * (1 - q) + 0.6; g.strokeStyle = rgba(GLOW, 0.75 * (1 - q) * (1 - q));
      g.beginPath(); g.arc(HUB_X, HUB_Y, r, 0, Math.PI * 2); g.stroke();
    }
    glow(g, HUB_X, HUB_Y, HUB_R * 1.25, [255, 90, 80], 0.18 + 0.12 * Math.sin(t * 2.4));
    for (let s = 0; s < 2; s++) {
      let best = 0;
      for (let i = 0; i < 3; i++) {
        const u = frac(t / TRIP + i / 3 + (s === 0 ? 1 / 6 : 0)), since = (1 - u) * TRIP;
        if (since < 0.6) best = Math.max(best, 1 - since / 0.6);
      }
      glow(g, SCREENS[s][0], SCREENS[s][1], 120, [255, 200, 190], 0.35 * best);
    }
    for (let s = 0; s < 2; s++) {
      const d = DOTS[s];
      g.fillStyle = bubble;
      g.beginPath(); g.roundRect ? g.roundRect(d[0] - 11, d[1] - 13, d[4] - d[0] + 22, 26, 6) : g.rect(d[0] - 11, d[1] - 13, d[4] - d[0] + 22, 26); g.fill();
      for (let i = 0; i < 3; i++) {
        const q = frac(t / 1.25 - i * 0.16 + s * 0.5), lift = q < 0.4 ? Math.sin(Math.PI * q / 0.4) : 0;
        const x = d[i * 2], y = d[i * 2 + 1] - lift * 6, r = 5 + lift * 1.4;
        glow(g, x, y, r * 2.6, GLOW, 0.35 + 0.4 * lift);
        g.fillStyle = rgba(WHITE, 0.78 + 0.22 * lift); g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill();
      }
    }
    for (let dir = 0; dir < 2; dir++) {
      for (let i = 0; i < 3; i++) {
        let u = frac(t / TRIP + i / 3 + (dir === 1 ? 1 / 6 : 0));
        if (dir === 1) u = 1 - u;
        const c = dir === 0 ? GLOW : GOLD;
        for (let tail = 4; tail >= 0; tail--) {
          const v = u + (dir === 0 ? -1 : 1) * tail * 0.012;
          if (v < 0 || v > 1) continue;
          const [x, y] = onLine(v);
          const inHub = Math.hypot(x - HUB_X, y - HUB_Y) < HUB_R - 6 ? 0.25 : 1;
          const a = inHub * (tail === 0 ? 1 : 0.5 * (1 - tail / 5));
          if (tail === 0) glow(g, x, y, 20, c, 0.75 * a);
          const r = tail === 0 ? 5.5 : 4 - tail * 0.5;
          g.fillStyle = rgba(tail === 0 ? WHITE : c, a); g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fill();
        }
      }
    }
    g.restore();
  }
  function bird(g, x, y, s, flap, color) {
    const tip = y + (-0.42 + 0.62 * flap) * s, bend = y - (0.38 - 0.22 * flap) * s;
    g.beginPath(); g.moveTo(x - s, tip); g.quadraticCurveTo(x - s * 0.5, bend, x, y); g.quadraticCurveTo(x + s * 0.5, bend, x + s, tip);
    g.lineWidth = Math.max(1.2, s * 0.17); g.lineCap = 'round'; g.lineJoin = 'round'; g.strokeStyle = color; g.stroke();
    g.fillStyle = color; g.beginPath(); g.ellipse(x, y + s * 0.04, s * 0.11, s * 0.1, 0, 0, Math.PI * 2); g.fill();
  }
  function sunAndBirds(g, pw, ph, t) {
    const [cx, cy, r] = sun(pw, ph), tilt = -10 * Math.PI / 180, birds = [];
    for (let i = 0; i < 6; i++) {
      const a = r * (1.4 + 0.12 * i), b = a * 0.46, ang = i * 1.05 + t * (0.62 + 0.06 * i);
      const ex = Math.cos(ang) * a, ey = Math.sin(ang) * b, depth = (Math.sin(ang) + 1) / 2;
      birds.push([cx + ex * Math.cos(tilt) - ey * Math.sin(tilt), cy + ex * Math.sin(tilt) + ey * Math.cos(tilt),
        r * 0.27 * (0.7 + 0.45 * depth), Math.sin(t * (7.5 + i * 0.6) + i * 1.7), depth]);
    }
    birds.filter(b => b[4] < 0.5).forEach(b => bird(g, b[0], b[1], b[2], b[3], 'rgba(52,18,24,0.59)'));
    glow(g, cx, cy, r * 1.55, [255, 230, 120], 0.42 + 0.12 * Math.sin(t * 1.6));
    const turn = t * 9 * Math.PI / 180, half = 5.2 * Math.PI / 180, inner = r * 0.52;
    g.fillStyle = 'rgb(255,212,12)'; g.beginPath();
    for (let i = 0; i < 24; i++) {
      const a = i * 15 * Math.PI / 180 + turn;
      g.moveTo(cx + Math.cos(a - half) * inner, cy + Math.sin(a - half) * inner);
      g.lineTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
      g.lineTo(cx + Math.cos(a + half) * inner, cy + Math.sin(a + half) * inner); g.closePath();
    }
    g.fill();
    g.fillStyle = 'rgb(0,104,196)'; g.beginPath(); g.arc(cx, cy, r * 0.48, 0, Math.PI * 2); g.fill();
    const disk = r * 0.40, dg = g.createRadialGradient(cx - disk * 0.25, cy - disk * 0.25, 0, cx - disk * 0.25, cy - disk * 0.25, disk * 1.3);
    dg.addColorStop(0, 'rgb(255,236,90)'); dg.addColorStop(1, 'rgb(248,196,0)');
    g.fillStyle = dg; g.beginPath(); g.arc(cx, cy, disk, 0, Math.PI * 2); g.fill();
    birds.filter(b => b[4] >= 0.5).forEach(b => bird(g, b[0], b[1], b[2], b[3], 'rgba(40,12,18,0.88)'));
  }
  function wave(g, w, h, sp, t) {
    const s = Math.min(1.25, Math.max(0.8, h / 760)), a = Math.sin(t * 0.9), b = Math.sin(t * 0.7 + 1.3), c = Math.sin(t * 0.55 + 2.1);
    g.beginPath();
    g.moveTo(0, h - (88 + 8 * b) * s);
    g.bezierCurveTo(w * 0.13, h - (58 - 7 * a) * s, w * 0.24, h - (26 + 6 * c) * s, w * 0.36, h - 22 * s);
    g.bezierCurveTo(w * 0.42, h - (20 - 4 * b) * s, w * 0.46, h - (30 + 5 * a) * s, sp, h - (40 + 6 * c) * s);
    g.lineTo(sp, h); g.lineTo(0, h); g.closePath();
    g.fillStyle = 'rgba(239,68,68,0.216)'; g.fill();
    const top = new Path2D();
    top.moveTo(0, h - (70 + 6 * a) * s);
    top.bezierCurveTo(w * 0.12, h - (40 + 7 * b) * s, w * 0.24, h - (10 + 3 * c) * s, w * 0.36, h - 8 * s);
    top.bezierCurveTo(w * 0.45, h - (6 + 3 * a) * s, w * 0.52, h - (34 + 6 * b) * s, w * 0.62, h - (58 + 7 * c) * s);
    top.bezierCurveTo(w * 0.74, h - (86 - 8 * a) * s, w * 0.88, h - (104 + 8 * b) * s, w + 2, h - (150 + 8 * c) * s);
    const fill = new Path2D(top); fill.lineTo(w + 2, h + 2); fill.lineTo(0, h + 2); fill.closePath();
    g.fillStyle = linear(g, 0, 0, w, 0, [[0, [214, 12, 20]], [0.45, [236, 26, 32]], [1, [205, 8, 16]]]); g.fill(fill);
    g.save(); g.clip(fill);
    const shade = g.createLinearGradient(0, h - 110 * s, 0, h);
    shade.addColorStop(0, 'rgba(120,0,0,0)'); shade.addColorStop(1, 'rgba(120,0,0,0.43)');
    g.fillStyle = shade; g.fillRect(0, h - 170 * s, w, 170 * s + 2);
    const run = frac(t / 7), x0 = w * (run * 1.6 - 0.3), bandW = Math.max(40, w * 0.25), light = g.createLinearGradient(x0, 0, x0 + bandW, 0);
    light.addColorStop(0, 'rgba(255,255,255,0)'); light.addColorStop(0.5, 'rgba(255,255,255,0.18)'); light.addColorStop(1, 'rgba(255,255,255,0)');
    g.fillStyle = light; g.fillRect(0, h - 170 * s, w, 170 * s + 2);
    g.restore();
    g.lineWidth = 2.2 * s; g.lineCap = 'round'; g.lineJoin = 'round'; g.strokeStyle = 'rgba(255,120,112,0.78)'; g.stroke(top);
  }

  // ---- frame loop: about 30 frames a second, only while the sign-in page is on screen ----
  const born = performance.now(), still_motion = matchMedia('(prefers-reduced-motion: reduce)');
  let last = 0, w = 0, h = 0, dpr = 1;
  function resize() {
    dpr = Math.min(2, window.devicePixelRatio || 1);
    w = screen.clientWidth; h = screen.clientHeight;
    canvas.width = Math.ceil(w * dpr); canvas.height = Math.ceil(h * dpr);
    document.documentElement.style.setProperty('--split', split(w) + 'px');
    frame(performance.now(), true);
  }
  function frame(now, force) {
    if (!force && (screen.classList.contains('hidden') || document.hidden)) return;
    if (!force && now - last < 31) return;
    last = now;
    const t = still_motion.matches ? 2 : (now - born) / 1000, sp = split(w);
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.drawImage(paintStill(w, h, dpr), 0, 0);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    if (sp < w) {
      ctx.save(); ctx.translate(sp, 0); ctx.beginPath(); ctx.rect(0, 0, w - sp, h); ctx.clip();
      if (photoReady) network(ctx, photoBounds(w - sp, h, photo.width, photo.height), t);
      sunAndBirds(ctx, w - sp, h, t);
      ctx.restore();
    }
    wave(ctx, w, h, sp, t);
  }
  function loop(now) { frame(now, false); requestAnimationFrame(loop); }
  window.addEventListener('resize', resize);
  new MutationObserver(() => { if (!screen.classList.contains('hidden')) resize(); }).observe(screen, { attributes: true, attributeFilter: ['class'] });
  resize();
  requestAnimationFrame(loop);

  // Form rows glide in one after another (CSS uses --i); the eye button shows the password.
  const stagger = () => document.querySelectorAll('.column').forEach(col => {
    let i = 0; for (const child of col.children) child.style.setProperty('--i', i++);
  });
  stagger();
  const eye = document.getElementById('eye'), box = document.getElementById('show-pass');
  const syncEye = () => {
    eye.querySelector('use').setAttribute('href', box.checked ? '#i-eye' : '#i-eye-off');
    eye.title = box.checked ? 'Hide password' : 'Show password';
  };
  eye.addEventListener('click', () => { box.checked = !box.checked; box.dispatchEvent(new Event('change')); });
  box.addEventListener('change', syncEye);
  document.querySelectorAll('.input').forEach(div => div.addEventListener('mousedown', e => {
    if (e.target === div || e.target.tagName === 'svg') { e.preventDefault(); div.querySelector('input').focus(); }
  }));
})();

(function () {
  'use strict';

  // GMNH G5 原型 v8：主屏幕仍是 ASCII 2D 切片；侧栏立体预览改用非 ASCII 的
  // 低分辨率像素立体渲染。相机为正等轴测（俯角 asin(1/√3)），yaw 可连续旋转。
  const SIZE = 7;
  const VIEW_W = 720;
  const VIEW_H = 620;
  const S = 36;
  const T = S / Math.sqrt(3);
  const H = 2 * S / Math.sqrt(3);
  const OX = 360;
  const OY = 312;
  const SCALE = S * Math.SQRT2;
  const ELEVATION = Math.asin(1 / Math.sqrt(3));
  const DEFAULT_YAW = -45;
  const PLAYER = { x: 3, y: 3, z: 3 };
  const IDENTITY = 'gmnh-7x7x7-trueiso-continuous-pixel-preview-v8';

  const TYPES = {
    air: { name: '空', rgb: [0, 0, 0], air: true },
    grass: { name: '草地', glyph: '.', rgb: [111, 186, 119] },
    stone: { name: '岩块', glyph: '#', rgb: [166, 183, 195] },
    water: { name: '水', glyph: '~', rgb: [76, 177, 231] },
    lava: { name: '熔岩', glyph: '~', rgb: [255, 132, 66] },
    trunk: { name: '树干', glyph: '|', rgb: [166, 116, 70] },
    leaves: { name: '树冠', glyph: 'T', rgb: [104, 198, 119] },
    ladder: { name: '梯子', glyph: 'H', rgb: [245, 198, 100] },
    machine: { name: '机器', glyph: 'M', rgb: [255, 171, 72] }
  };

  const canvas = document.getElementById('cube');
  const ctx = canvas.getContext('2d');
  const viewReadout = document.getElementById('view-readout');
  const compass = document.getElementById('compass');
  const perfValue = document.getElementById('perf-value');
  const pickInfo = document.getElementById('pick-info');
  const autoButton = document.getElementById('toggle-auto');
  const layerValue = document.getElementById('layer-value');
  const layerGrid = document.getElementById('layer-grid');
  const legend = document.getElementById('legend');
  const state = {
    yaw: DEFAULT_YAW,
    autoRotate: false,
    dragging: false,
    dragX: 0,
    layer: PLAYER.z,
    selected: null,
    hover: null,
    frameMs: 0,
    frames: 0,
    lastFaces: []
  };

  const volume = new Array(SIZE * SIZE * SIZE).fill('air');
  function index(x, y, z) { return (z * SIZE + y) * SIZE + x; }
  function inCube(x, y, z) { return x >= 0 && x < SIZE && y >= 0 && y < SIZE && z >= 0 && z < SIZE; }
  function put(x, y, z, type) { if (inCube(x, y, z)) volume[index(x, y, z)] = type; }
  function at(x, y, z) { return inCube(x, y, z) ? volume[index(x, y, z)] : 'air'; }
  function clamp(v, lo, hi) { return Math.min(hi, Math.max(lo, v)); }

  function buildSample() {
    for (let y = 0; y < SIZE; y++) {
      for (let x = 0; x < SIZE; x++) {
        put(x, y, 0, 'stone');
        put(x, y, 1, 'grass');
      }
    }
    for (let y = 4; y <= 5; y++) for (let x = 4; x <= 5; x++) put(x, y, 1, 'water');
    for (let y = 4; y <= 5; y++) for (let x = 0; x <= 1; x++) put(x, y, 1, 'lava');
    for (let z = 2; z <= 4; z++) {
      for (let y = 0; y <= 1; y++) for (let x = 0; x <= 1; x++) put(x, y, z, 'stone');
    }
    for (let y = 0; y <= 1; y++) for (let x = 0; x <= 1; x++) put(x, y, 5, 'stone');
    put(5, 5, 2, 'trunk'); put(5, 5, 3, 'trunk');
    for (const [dx, dy] of [[0, 0], [1, 0], [-1, 0], [0, 1], [0, -1]]) put(5 + dx, 5 + dy, 4, 'leaves');
    put(5, 5, 5, 'leaves');
    for (let z = 1; z <= 4; z++) put(3, 4, z, 'ladder');
    for (let y = 2; y <= 3; y++) for (let x = 4; x <= 5; x++) put(x, y, 2, 'machine');
    put(4, 2, 4, 'stone'); put(5, 2, 4, 'stone');
  }

  const norm3 = (a) => { const l = Math.hypot(a[0], a[1], a[2]) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
  const cross3 = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const dot3 = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];

  // 正等轴测：三个世界轴投影后两两成 120°、长度相等。
  // 俯角 asin(1/√3) ≈35.264°；水平半宽 S；每条立方体棱投影长 H=2S/√3。
  // 当 yaw=-45° 时 +x 右下、+y 左下，单方块外轮廓是边长 2S/√3 的正六边形。
  function cameraParts(yawDeg) {
    const yaw = yawDeg * Math.PI / 180;
    const ce = Math.cos(ELEVATION);
    const se = Math.sin(ELEVATION);
    const toCamera = [ce * Math.cos(yaw), ce * Math.sin(yaw), se];
    const forward = toCamera.map((v) => -v);
    const right = norm3(cross3(forward, [0, 0, 1]));
    const up = norm3(cross3(right, forward));
    return { yaw, toCamera, forward, right, up };
  }
  function projectPoint(p, cam) {
    const d = [p[0] - 3.5, p[1] - 3.5, p[2] - 3.5];
    return [OX + dot3(d, cam.right) * SCALE, OY - dot3(d, cam.up) * SCALE];
  }

  const FACE_SPECS = [
    { name: '+x', normal: [1, 0, 0], corners: (x, y, z) => [[x + 1, y, z], [x + 1, y + 1, z], [x + 1, y + 1, z + 1], [x + 1, y, z + 1]] },
    { name: '-x', normal: [-1, 0, 0], corners: (x, y, z) => [[x, y, z], [x, y, z + 1], [x, y + 1, z + 1], [x, y + 1, z]] },
    { name: '+y', normal: [0, 1, 0], corners: (x, y, z) => [[x, y + 1, z], [x, y + 1, z + 1], [x + 1, y + 1, z + 1], [x + 1, y + 1, z]] },
    { name: '-y', normal: [0, -1, 0], corners: (x, y, z) => [[x, y, z], [x + 1, y, z], [x + 1, y, z + 1], [x, y, z + 1]] },
    { name: '+z', normal: [0, 0, 1], corners: (x, y, z) => [[x, y, z + 1], [x + 1, y, z + 1], [x + 1, y + 1, z + 1], [x, y + 1, z + 1]] },
    { name: '-z', normal: [0, 0, -1], corners: (x, y, z) => [[x, y, z], [x, y + 1, z], [x + 1, y + 1, z], [x + 1, y, z]] }
  ];

  function hash4(a, b, c, d) {
    let h = Math.imul(a + 11, 374761393) ^ Math.imul(b + 17, 668265263)
      ^ Math.imul(c + 23, 2147483647) ^ Math.imul(d + 29, 1274126177);
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
  }
  function rgb(base, factor) {
    return `rgb(${Math.round(clamp(base[0] * factor, 0, 255))},${Math.round(clamp(base[1] * factor, 0, 255))},${Math.round(clamp(base[2] * factor, 0, 255))})`;
  }
  function faceBaseFactor(normal, cam) {
    if (normal[2] > 0.5) return 1.06;
    if (normal[2] < -0.5) return 0.48;
    return 0.73 + 0.14 * (normal[0] * cam.right[0] + normal[1] * cam.right[1]);
  }

  function tracePoly(points) {
    ctx.beginPath();
    ctx.moveTo(points[0][0], points[0][1]);
    for (let i = 1; i < points.length; i++) ctx.lineTo(points[i][0], points[i][1]);
    ctx.closePath();
  }
  // 双线性取面内点：p0 左上、p1 右上、p2 右下、p3 左下。
  function onFace(poly, s, t) {
    const topX = poly[0][0] + (poly[1][0] - poly[0][0]) * s;
    const topY = poly[0][1] + (poly[1][1] - poly[0][1]) * s;
    const bottomX = poly[3][0] + (poly[2][0] - poly[3][0]) * s;
    const bottomY = poly[3][1] + (poly[2][1] - poly[3][1]) * s;
    return [topX + (bottomX - topX) * t, topY + (bottomY - topY) * t];
  }

  function drawFaceDetail(poly, type, kind, id) {
    const seed = id * 31 + (kind === 'top' ? 1 : kind === 'u' ? 2 : 3);
    ctx.save();
    tracePoly(poly);
    ctx.clip();
    if (type === 'water' || type === 'lava') {
      ctx.strokeStyle = type === 'water' ? 'rgba(210,246,255,.55)' : 'rgba(255,238,170,.62)';
      ctx.lineWidth = 2;
      for (let i = 0; i < 3; i++) {
        const t = 0.24 + i * 0.24 + hash4(seed, i, 2, 0) * 0.04;
        const a = onFace(poly, 0.1 + hash4(seed, i, 3, 0) * 0.15, t);
        const b = onFace(poly, 0.62 + hash4(seed, i, 4, 0) * 0.22, t);
        ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); ctx.stroke();
      }
    } else if (type === 'ladder') {
      ctx.strokeStyle = 'rgba(62,42,22,.72)';
      ctx.lineWidth = 2;
      for (const s of [0.26, 0.74]) {
        const a = onFace(poly, s, 0.08); const b = onFace(poly, s, 0.92);
        ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); ctx.stroke();
      }
      for (const t of [0.3, 0.55, 0.8]) {
        const a = onFace(poly, 0.2, t); const b = onFace(poly, 0.8, t);
        ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); ctx.stroke();
      }
    } else if (type === 'trunk') {
      ctx.strokeStyle = 'rgba(80,50,28,.55)';
      ctx.lineWidth = 2;
      for (const s of [0.32, 0.68]) {
        const a = onFace(poly, s, 0.08); const b = onFace(poly, s, 0.94);
        ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); ctx.stroke();
      }
    } else if (type === 'machine') {
      // 机器的深色面板 + 亮灯，增强可辨性（非 ASCII 图形）。
      const panel = [onFace(poly, .22, .22), onFace(poly, .78, .22), onFace(poly, .78, .78), onFace(poly, .22, .78)];
      tracePoly(panel); ctx.fillStyle = 'rgba(54,37,25,.82)'; ctx.fill();
      const led = onFace(poly, .5, .5);
      ctx.fillStyle = 'rgba(255,238,156,.96)'; ctx.fillRect(led[0] - 2, led[1] - 2, 4, 4);
      ctx.fillStyle = 'rgba(255,255,255,.78)'; ctx.fillRect(led[0] - 1, led[1] - 3, 2, 2);
    } else {
      const count = (type === 'grass' || type === 'leaves') ? 4 : 3;
      for (let i = 0; i < count; i++) {
        const s = 0.14 + hash4(seed, i, 1, 0) * 0.72;
        const t = 0.14 + hash4(seed, i, 2, 0) * 0.72;
        const p = onFace(poly, s, t);
        ctx.fillStyle = i % 2 ? 'rgba(255,255,255,.16)' : 'rgba(0,0,0,.20)';
        ctx.fillRect(Math.round(p[0]) - 1, Math.round(p[1]) - 1, 3, 2);
      }
    }
    ctx.restore();
  }

  function drawFace(face, cam) {
    const def = TYPES[face.type];
    const factor = faceBaseFactor(face.normal, cam);
    tracePoly(face.poly);
    ctx.fillStyle = rgb(def.rgb, factor);
    ctx.fill();
    drawFaceDetail(face.poly, face.type, face.kind, face.id);
    tracePoly(face.poly);
    ctx.strokeStyle = 'rgba(3,12,16,.96)';
    ctx.lineWidth = 2;
    ctx.lineJoin = 'round';
    ctx.stroke();
    // 顶部细高光：顶面/侧面都只画左上两条边中的一条很细的亮边。
    if (face.normal[2] > 0.5) {
      ctx.beginPath(); ctx.moveTo(face.poly[0][0], face.poly[0][1]); ctx.lineTo(face.poly[1][0], face.poly[1][1]);
      ctx.strokeStyle = 'rgba(255,250,222,.38)'; ctx.lineWidth = 1.5; ctx.stroke();
    }
  }

  function pointInPoly(x, y, poly) {
    let inside = false;
    for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) {
      const xi = poly[i][0], yi = poly[i][1], xj = poly[j][0], yj = poly[j][1];
      const intersect = ((yi > y) !== (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi);
      if (intersect) inside = !inside;
    }
    return inside;
  }
  function findFaceAt(x, y) {
    for (let i = state.lastFaces.length - 1; i >= 0; i--) {
      if (pointInPoly(x, y, state.lastFaces[i].poly)) return state.lastFaces[i];
    }
    return null;
  }

  function render() {
    const t0 = performance.now();
    const cam = cameraParts(state.yaw);
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.fillStyle = '#061014';
    ctx.fillRect(0, 0, VIEW_W, VIEW_H);
    // 圆形地台阴影（非 ASCII 的像素/色块）为立体预览提供落地感。
    ctx.save();
    ctx.beginPath();
    ctx.ellipse(OX, OY + 7 * T + 6, 180, 44, 0, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(0,0,0,.28)';
    ctx.fill();
    ctx.restore();

    const faces = [];
    for (let z = 0; z < SIZE; z++) {
      for (let y = 0; y < SIZE; y++) {
        for (let x = 0; x < SIZE; x++) {
          const type = at(x, y, z);
          if (type === 'air') continue;
          const id = (z * SIZE + y) * SIZE + x;
          for (let si = 0; si < FACE_SPECS.length; si++) {
            const spec = FACE_SPECS[si];
            const n = spec.normal;
            if (dot3(n, cam.toCamera) <= 1e-6) continue;
            if (at(x + n[0], y + n[1], z + n[2]) !== 'air') continue;
            const corners = spec.corners(x, y, z);
            const center = [0, 0, 0];
            for (const p of corners) { center[0] += p[0] / 4; center[1] += p[1] / 4; center[2] += p[2] / 4; }
            faces.push({
              kind: spec.name, normal: n, type, id: id * 10 + si, x, y, z,
              poly: corners.map((p) => projectPoint(p, cam)),
              depth: dot3(center, cam.toCamera)
            });
          }
        }
      }
    }
    faces.sort((a, b) => a.depth - b.depth);

    state.lastFaces = [];
    for (const f of faces) {
      drawFace(f, cam);
      state.lastFaces.push(f);
    }

    if (state.selected) {
      const sf = state.lastFaces.find((f) => f.id === state.selected.id);
      if (sf) { tracePoly(sf.poly); ctx.strokeStyle = '#fff2b2'; ctx.lineWidth = 3; ctx.stroke(); }
    } else if (state.hover) {
      const hf = state.lastFaces.find((f) => f.id === state.hover.id);
      if (hf) { tracePoly(hf.poly); ctx.strokeStyle = 'rgba(255,242,178,.7)'; ctx.lineWidth = 2; ctx.stroke(); }
    }

    // 角色：非 ASCII 预览中用一个金色菱形罗盘/圆环标记体积中心。
    const pc = projectPoint([3.5, 3.5, 3.5], cam);
    ctx.save();
    ctx.translate(pc[0], pc[1]);
    ctx.beginPath(); ctx.moveTo(0, -17); ctx.lineTo(15, 0); ctx.lineTo(0, 17); ctx.lineTo(-15, 0); ctx.closePath();
    ctx.fillStyle = 'rgba(241,197,106,.95)'; ctx.fill();
    ctx.strokeStyle = '#0a1313'; ctx.lineWidth = 3; ctx.stroke();
    ctx.beginPath(); ctx.arc(0, 0, 4, 0, Math.PI * 2); ctx.fillStyle = '#152015'; ctx.fill();
    ctx.restore();

    state.frameMs = performance.now() - t0;
    state.frames++;
    perfValue.textContent = `${state.frameMs.toFixed(1)} ms`;
  }

  function renderLayer() {
    layerValue.textContent = `Z = ${state.layer}`;
    layerGrid.innerHTML = '';
    for (let y = SIZE - 1; y >= 0; y--) {
      for (let x = 0; x < SIZE; x++) {
        const span = document.createElement('span');
        const type = at(x, y, state.layer);
        if (state.layer === PLAYER.z && x === PLAYER.x && y === PLAYER.y) {
          span.className = 'is-player'; span.textContent = '@'; span.title = '玩家 @';
        } else if (type === 'air') {
          span.textContent = ' '; span.title = '空';
        } else {
          const def = TYPES[type];
          span.textContent = def.glyph;
          span.style.color = `rgb(${def.rgb.join(',')})`;
          span.title = `${def.name} (${x},${y},${state.layer})`;
        }
        layerGrid.appendChild(span);
      }
    }
    document.getElementById('layer-note').textContent = state.layer === PLAYER.z
      ? '上为 y+，右为 x+。@ = 角色。主屏幕的当前 Z 层仍是 ASCII；右侧 3D 只是独立立体预览。'
      : `上为 y+，右为 x+。当前查看 Z=${state.layer} 的 ASCII 地形；角色仍在 Z=${PLAYER.z}。`;
  }

  function updateLegend() {
    legend.innerHTML = '';
    for (const def of Object.values(TYPES)) {
      if (def.air) continue;
      const li = document.createElement('li');
      li.innerHTML = `<b style="--c:rgb(${def.rgb.join(',')})">${def.glyph}</b><span>${def.name}</span>`;
      legend.appendChild(li);
    }
  }

  function updateReadout() {
    const yaw = ((state.yaw % 360) + 360) % 360;
    viewReadout.textContent = `yaw ${yaw.toFixed(1)}° · 正等轴测 · 连续旋转`;
    autoButton.setAttribute('aria-pressed', String(state.autoRotate));
    autoButton.textContent = `自动旋转：${state.autoRotate ? '开' : '关'}`;
    if (compass) compass.textContent = '真等距投影：三轴等长、互成120°；单方块外轮廓为正六边形 · yaw 连续，可用按钮离散45°';
  }
  function stepYaw(delta) {
    state.yaw += delta;
    state.selected = null; state.hover = null;
    updateReadout(); render();
  }
  function resetView() {
    state.yaw = DEFAULT_YAW; state.selected = null; state.hover = null;
    pickInfo.textContent = '已重置到默认朝向。'; updateReadout(); render();
  }
  function setAuto(value) { state.autoRotate = Boolean(value); updateReadout(); }

  function cellFromEvent(ev) {
    const rect = canvas.getBoundingClientRect();
    const x = (ev.clientX - rect.left) / rect.width * VIEW_W;
    const y = (ev.clientY - rect.top) / rect.height * VIEW_H;
    return { x, y };
  }
  function hitFromEvent(ev) { const p = cellFromEvent(ev); return findFaceAt(p.x, p.y); }
  function describeHit(hit) {
    return `命中 (x=${hit.x}, y=${hit.y}, z=${hit.z}) · ${TYPES[hit.type].name} · 面=${hit.kind} · 双击把主层切到 Z=${hit.z}`;
  }

  let lastTime = performance.now();
  function tick(now) {
    const dt = Math.min(0.05, (now - lastTime) / 1000);
    lastTime = now;
    if (state.autoRotate && !state.dragging) {
      state.yaw += dt * 22;
      updateReadout(); render();
    }
    requestAnimationFrame(tick);
  }

  canvas.addEventListener('pointerdown', (ev) => {
    state.dragging = true; state.dragX = ev.clientX; state.autoRotate = false; updateReadout();
    canvas.setPointerCapture(ev.pointerId);
  });
  canvas.addEventListener('pointermove', (ev) => {
    if (state.dragging) {
      const dx = ev.clientX - state.dragX;
      if (dx !== 0) {
        state.yaw += dx * 0.35;
        state.dragX = ev.clientX; state.selected = null; state.hover = null;
        updateReadout(); render();
      }
      return;
    }
    const hit = hitFromEvent(ev);
    if (hit) {
      state.hover = hit;
      pickInfo.textContent = `悬停 (x=${hit.x}, y=${hit.y}, z=${hit.z}) · ${TYPES[hit.type].name} [${hit.kind}]`;
      render();
    } else if (state.hover) { state.hover = null; render(); }
  });
  canvas.addEventListener('pointerup', () => { state.dragging = false; });
  canvas.addEventListener('pointercancel', () => { state.dragging = false; });
  canvas.addEventListener('click', (ev) => {
    const hit = hitFromEvent(ev);
    if (!hit) { pickInfo.textContent = '没有命中面。请点一个可见方块或旋转朝向。'; return; }
    state.selected = hit; pickInfo.textContent = describeHit(hit); render();
  });
  canvas.addEventListener('dblclick', (ev) => {
    const hit = hitFromEvent(ev);
    if (hit) { state.layer = hit.z; renderLayer(); pickInfo.textContent = `已把 ASCII 主层切到 Z=${hit.z}（角色仍在 Z=${PLAYER.z}）。`; render(); }
  });

  document.getElementById('reset-view').addEventListener('click', resetView);
  autoButton.addEventListener('click', () => setAuto(!state.autoRotate));
  const turnLeft = document.getElementById('turn-left');
  const turnRight = document.getElementById('turn-right');
  if (turnLeft) turnLeft.addEventListener('click', () => stepYaw(-45));
  if (turnRight) turnRight.addEventListener('click', () => stepYaw(45));
  document.getElementById('layer-down').addEventListener('click', () => { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); });
  document.getElementById('layer-up').addEventListener('click', () => { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); });

  window.addEventListener('keydown', (ev) => {
    if (ev.target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(ev.target.tagName)) return;
    const key = ev.key;
    if (key === 'ArrowLeft') state.yaw -= 5;
    else if (key === 'ArrowRight') state.yaw += 5;
    else if (key === '[') { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); return; }
    else if (key === ']') { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); return; }
    else if (key === 'r' || key === 'R') { resetView(); return; }
    else if (key === ' ') { setAuto(!state.autoRotate); ev.preventDefault(); return; }
    else return;
    if (['ArrowLeft', 'ArrowRight'].includes(key)) {
      state.autoRotate = false; state.selected = null; state.hover = null; ev.preventDefault();
      updateReadout(); render();
    }
  });

  buildSample(); updateLegend(); renderLayer(); updateReadout();
  window.gmnhIsometricPreview = {
    identity: IDENTITY,
    getState: () => ({
      yaw: state.yaw, yawNormalized: ((state.yaw % 360) + 360) % 360,
      autoRotate: state.autoRotate, layer: state.layer,
      frameMs: state.frameMs, frames: state.frames, viewW: VIEW_W, viewH: VIEW_H, faceCount: state.lastFaces.length,
      visibleTypes: [...new Set(state.lastFaces.map((f) => f.type))]
    }),
    setAuto,
    setYaw(yaw) { state.autoRotate = false; state.selected = null; state.hover = null; state.yaw = Number(yaw) || 0; updateReadout(); render(); },
    setDirection(d) { state.autoRotate = false; state.selected = null; state.hover = null; state.yaw = DEFAULT_YAW + ((Math.floor(d) % 4) + 4) % 4 * 90; updateReadout(); render(); },
    setLayer(z) { state.layer = clamp(Math.floor(z), 0, SIZE - 1); renderLayer(); },
    findFaceOfType(type) {
      const found = state.lastFaces.find((f) => f.type === type);
      if (!found) return null;
      return { id: found.id, type: found.type, x: found.x, y: found.y, z: found.z, kind: found.kind, poly: found.poly };
    },
    faceCentroid(type) {
      const f = state.lastFaces.find((x) => x.type === type);
      if (!f) return null;
      return [f.poly.reduce((s, p) => s + p[0], 0) / f.poly.length, f.poly.reduce((s, p) => s + p[1], 0) / f.poly.length];
    },
    pickableFaceOfType(type) {
      for (let i = state.lastFaces.length - 1; i >= 0; i--) {
        const f = state.lastFaces[i];
        if (f.type !== type) continue;
        const cx = f.poly.reduce((s, p) => s + p[0], 0) / f.poly.length;
        const cy = f.poly.reduce((s, p) => s + p[1], 0) / f.poly.length;
        const hit = findFaceAt(cx, cy);
        if (hit && hit.id === f.id) return { id: f.id, type: f.type, x: f.x, y: f.y, z: f.z, kind: f.kind, poly: f.poly, centroid: [cx, cy] };
      }
      return null;
    },
    hitAtPoint(x, y) { const f = findFaceAt(x, y); return f ? { id: f.id, type: f.type, x: f.x, y: f.y, z: f.z, kind: f.kind } : null; },
    getCamera: () => { const c = cameraParts(state.yaw); return { yaw: state.yaw, elevationDeg: ELEVATION * 180 / Math.PI, scale: SCALE, S, T, H, OX, OY, toCamera: c.toCamera, right: c.right, up: c.up }; },
    renderNow() { render(); return state.frameMs; }
  };

  render();
  requestAnimationFrame(tick);
})();

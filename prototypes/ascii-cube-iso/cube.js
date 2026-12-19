(function () {
  'use strict';

  // v3：先把“可转视角”量化为 4 个 90° 等距朝向，验证真正的规则字形贴片。
  // 几何是看不见的：只保留投影函数；看见的每个字符来自方块面的固定贴片。
  const SIZE = 7;
  const COLS = 59;
  const ROWS = 54;
  const CELL_W = 12;
  const CELL_H = 15;
  const LOGICAL_W = COLS * CELL_W;
  const LOGICAL_H = ROWS * CELL_H;
  const S = 4;            // +x / -y 在屏幕上的水平步长（字符格）
  const T = 2;            // 等距顶面斜边的垂直步长
  const H = 3;            // 一层方块的高度（字符行）
  const ORIGIN_COL = 29;
  const ORIGIN_ROW = 23;
  const PLAYER = { x: 3, y: 3, z: 3 };
  const IDENTITY = 'gmnh-7x7x7-iso-glyph-tiles-v3';
  const DEFAULT_ORIENTATION = 0;

  const TYPES = {
    air: { glyph: ' ', name: '空', rgb: [0, 0, 0], air: true },
    grass: { glyph: '.', name: '草地', rgb: [111, 186, 119] },
    stone: { glyph: '#', name: '岩块', rgb: [169, 185, 196] },
    water: { glyph: '~', name: '水', rgb: [76, 177, 231] },
    lava: { glyph: '~', name: '熔岩', rgb: [255, 130, 66] },
    trunk: { glyph: '|', name: '树干', rgb: [171, 120, 73] },
    leaves: { glyph: 'T', name: '树冠', rgb: [105, 200, 121] },
    ladder: { glyph: 'H', name: '梯子', rgb: [246, 201, 104] },
    machine: { glyph: 'M', name: '机器', rgb: [255, 174, 76] }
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
    yaw: 0,
    pitch: 30,
    distance: 18.5,
    orientation: DEFAULT_ORIENTATION,
    autoRotate: false,
    dragging: false,
    dragX: 0,
    dragY: 0,
    layer: PLAYER.z,
    selected: null,
    frameMs: 0,
    frames: 0,
    lastFrameHits: new Array(COLS * ROWS).fill(null)
  };

  const volume = new Array(SIZE * SIZE * SIZE).fill('air');
  function index(x, y, z) { return (z * SIZE + y) * SIZE + x; }
  function inCube(x, y, z) { return x >= 0 && x < SIZE && y >= 0 && y < SIZE && z >= 0 && z < SIZE; }
  function put(x, y, z, type) { if (inCube(x, y, z)) volume[index(x, y, z)] = type; }
  function at(x, y, z) { return inCube(x, y, z) ? volume[index(x, y, z)] : 'air'; }

  function buildSample() {
    for (let y = 0; y < SIZE; y++) {
      for (let x = 0; x < SIZE; x++) {
        put(x, y, 0, 'stone');
        put(x, y, 1, 'grass');
      }
    }
    for (let y = 4; y <= 5; y++) for (let x = 4; x <= 5; x++) put(x, y, 1, 'water');
    for (let y = 4; y <= 5; y++) for (let x = 0; x <= 1; x++) put(x, y, 1, 'lava');
    // 2×2、3 层高石塔 + 顶盖。
    for (let z = 2; z <= 4; z++) {
      for (let y = 0; y <= 1; y++) for (let x = 0; x <= 1; x++) put(x, y, z, 'stone');
    }
    for (let y = 0; y <= 1; y++) for (let x = 0; x <= 1; x++) put(x, y, 5, 'stone');
    // 树：树干 z=2..3，树冠 z=4..5。
    put(5, 5, 2, 'trunk'); put(5, 5, 3, 'trunk');
    for (const [dx, dy] of [[0, 0], [1, 0], [-1, 0], [0, 1], [0, -1]]) put(5 + dx, 5 + dy, 4, 'leaves');
    put(5, 5, 5, 'leaves');
    // 梯子和 2×2 机器。
    for (let z = 1; z <= 4; z++) put(3, 4, z, 'ladder');
    for (let y = 2; y <= 3; y++) for (let x = 4; x <= 5; x++) put(x, y, 2, 'machine');
    put(4, 2, 4, 'stone'); put(5, 2, 4, 'stone');
  }

  function clamp(v, lo, hi) { return Math.min(hi, Math.max(lo, v)); }

  // 朝向 q 是绕竖直轴旋转的 90° 档位，只改变 view(u,v) 与原始(x,y)的对应。
  function toView(x, y, q) {
    q = ((q % 4) + 4) % 4;
    if (q === 0) return [x, y];
    if (q === 1) return [y, SIZE - 1 - x];
    if (q === 2) return [SIZE - 1 - x, SIZE - 1 - y];
    return [SIZE - 1 - y, x];
  }
  function fromView(u, v, q) {
    q = ((q % 4) + 4) % 4;
    if (q === 0) return [u, v];
    if (q === 1) return [SIZE - 1 - v, u];
    if (q === 2) return [SIZE - 1 - u, SIZE - 1 - v];
    return [v, SIZE - 1 - u];
  }

  // 投影的是方块角点（列, 行）。某个方块 z 顶面的最高角点是 project(u,v,z+1)。
  function project(u, v, z) {
    return [ORIGIN_COL + (u - v) * S, ORIGIN_ROW + (u + v) * T - z * H];
  }

  // ---------- 规则字形贴片 ----------
  // 一个面先由它的投影四边形定义；多边形内部格用材质字形，周界格用 + - | / \。
  // 这是固定的“面贴片”模板，不再按每格射线命中后的邻域亮度提亮。
  function inTop(dc, dr) {
    return Math.abs(dc) / S + Math.abs(dr - T) / T <= 1 + 1e-9;
  }
  function inParallelogram(dc, dr, A, ab, ad) {
    const det = ab[0] * ad[1] - ab[1] * ad[0];
    const px = dc - A[0];
    const py = dr - A[1];
    const s = (px * ad[1] - py * ad[0]) / det;
    const t = (ab[0] * py - ab[1] * px) / det;
    return s >= -1e-9 && s <= 1 + 1e-9 && t >= -1e-9 && t <= 1 + 1e-9;
  }
  function borderChar(L, R, U, D) {
    const n = (L ? 1 : 0) + (R ? 1 : 0) + (U ? 1 : 0) + (D ? 1 : 0);
    if (n >= 3) return '+';
    if (n === 2) {
      if (L && R) return '|';
      if (U && D) return '-';
      if (L && U) return '/';
      if (R && U) return '\\';
      if (L && D) return '\\';
      if (R && D) return '/';
    }
    return (L || R) ? '|' : '-';
  }
  function makeTemplate(inside, cMin, cMax, rMin, rMax) {
    const cells = [];
    const mask = new Map();
    for (let r = rMin; r <= rMax; r++) {
      for (let c = cMin; c <= cMax; c++) {
        if (inside(c, r)) {
          cells.push([c, r]);
          mask.set(c + ',' + r, true);
        }
      }
    }
    return cells.map(([c, r]) => {
      const L = !mask.has((c - 1) + ',' + r);
      const R = !mask.has((c + 1) + ',' + r);
      const U = !mask.has(c + ',' + (r - 1));
      const D = !mask.has(c + ',' + (r + 1));
      const border = L || R || U || D;
      return { dc: c, dr: r, border, glyph: border ? borderChar(L, R, U, D) : null };
    });
  }

  const TOP_TEMPLATE = makeTemplate(inTop, -S, S, 0, 2 * T);
  const U_TEMPLATE = makeTemplate(
    (c, r) => inParallelogram(c, r, [S, T], [-S, T], [0, H]), 0, S, T, 2 * T + H);
  const V_TEMPLATE = makeTemplate(
    (c, r) => inParallelogram(c, r, [-S, T], [S, T], [0, H]), -S, 0, T, 2 * T + H);

  function faceColor(typeDef, normal) {
    const light = Math.max(0, normal[0] * 0.35 + normal[1] * -0.45 + normal[2] * 0.82);
    let shade = 0.62 + 0.55 * light;
    const [r, g, b] = typeDef.rgb;
    return `rgb(${Math.round(clamp(r * shade, 0, 255))},${Math.round(clamp(g * shade, 0, 255))},${Math.round(clamp(b * shade, 0, 255))})`;
  }

  function orientedAt(u, v, z, q) {
    if (z < 0 || z >= SIZE || u < 0 || u >= SIZE || v < 0 || v >= SIZE) return 'air';
    const [x, y] = fromView(u, v, q);
    return at(x, y, z);
  }

  function render() {
    const t0 = performance.now();
    state.lastFrameHits.fill(null);
    const q = state.orientation;
    const normalTop = [0, 0, 1];
    const normalU = [1, 0, 0];
    const normalV = [0, 1, 0];

    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.fillStyle = '#061014';
    ctx.fillRect(0, 0, LOGICAL_W, LOGICAL_H);

    // 先收集可见面，再从远到近覆盖到字符缓冲。面是看不见的四边形；
    // 贴上去的每个字符都由固定形状的顶面/侧面模板决定。
    const faces = [];
    for (let z = 0; z < SIZE; z++) {
      for (let v = 0; v < SIZE; v++) {
        for (let u = 0; u < SIZE; u++) {
          if (orientedAt(u, v, z, q) === 'air') continue;
          if (orientedAt(u, v, z + 1, q) === 'air') {
            faces.push({ kind: 'top', u, v, z, depth: u + v + z + 1.0 });
          }
          if (orientedAt(u + 1, v, z, q) === 'air') {
            faces.push({ kind: 'u', u, v, z, depth: u + v + z + 0.8 });
          }
          if (orientedAt(u, v + 1, z, q) === 'air') {
            faces.push({ kind: 'v', u, v, z, depth: u + v + z + 0.7 });
          }
        }
      }
    }
    faces.sort((a, b) => a.depth - b.depth);

    const buffer = new Array(COLS * ROWS).fill(null);
    for (const face of faces) {
      const type = orientedAt(face.u, face.v, face.z, q);
      const def = TYPES[type];
      const [baseC, baseR] = project(face.u, face.v, face.z + 1);
      const template = face.kind === 'top' ? TOP_TEMPLATE : face.kind === 'u' ? U_TEMPLATE : V_TEMPLATE;
      const normal = face.kind === 'top' ? normalTop : face.kind === 'u' ? normalU : normalV;
      const fill = faceColor(def, normal);
      const borderAlpha = 0.72 + 0.24 * Math.max(0, normal[0] * 0.35 + normal[1] * -0.45 + normal[2] * 0.82);
      // 三个可见方向使用不同边框色系，转动时靠颜色也能立刻判断顶面与左右侧面。
      const borderRgb = face.kind === 'top' ? [246, 224, 166] : face.kind === 'u' ? [155, 218, 203] : [137, 164, 188];
      const borderColor = `rgba(${borderRgb[0]},${borderRgb[1]},${borderRgb[2]},${borderAlpha.toFixed(3)})`;
      const [ox, oy] = fromView(face.u, face.v, q);
      for (const t of template) {
        const col = baseC + t.dc;
        const row = baseR + t.dr;
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) continue;
        const idx = row * COLS + col;
        buffer[idx] = { glyph: t.border ? t.glyph : def.glyph, color: t.border ? borderColor : fill, border: t.border };
        state.lastFrameHits[idx] = {
          type, x: ox, y: oy, z: face.z,
          normal, t: face.depth,
          face: face.kind, glyph: buffer[idx].glyph
        };
      }
    }

    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    for (let row = 0; row < ROWS; row++) {
      for (let col = 0; col < COLS; col++) {
        const cell = buffer[row * COLS + col];
        if (!cell) continue;
        ctx.font = `${cell.border ? '700 ' : ''}14px "Cascadia Mono", "Consolas", "Liberation Mono", monospace`;
        ctx.fillStyle = cell.color;
        ctx.fillText(cell.glyph, (col + 0.5) * CELL_W, (row + 0.5) * CELL_H + 0.5);
      }
    }

    // 角色 @：屏幕中心是体积中心；用金色反色块盖住这一格。
    const centerCol = ORIGIN_COL;
    const centerRow = Math.round(ORIGIN_ROW + 3.5 * 2 * T - 3.5 * H);
    ctx.fillStyle = '#f1c56a';
    ctx.fillRect(centerCol * CELL_W + 1, centerRow * CELL_H + 1, CELL_W - 2, CELL_H - 2);
    ctx.strokeStyle = '#fff3c4';
    ctx.lineWidth = 1;
    ctx.strokeRect(centerCol * CELL_W + 0.5, centerRow * CELL_H + 0.5, CELL_W - 1, CELL_H - 1);
    ctx.fillStyle = '#131609';
    ctx.font = '900 15px "Cascadia Mono", "Consolas", monospace';
    ctx.fillText('@', (centerCol + 0.5) * CELL_W, (centerRow + 0.5) * CELL_H + 0.5);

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
          span.className = 'is-player';
          span.textContent = '@';
          span.title = '玩家 @';
        } else if (type === 'air') {
          span.textContent = ' ';
          span.title = '空';
        } else {
          const def = TYPES[type];
          span.textContent = def.glyph;
          span.style.color = `rgb(${def.rgb.join(',')})`;
          span.title = `${def.name} (${x},${y},${state.layer})`;
        }
        layerGrid.appendChild(span);
      }
    }
    const note = document.getElementById('layer-note');
    note.textContent = state.layer === PLAYER.z
      ? '上为 y+，右为 x+。@ = 角色。当前层是 2D 主视图的可编辑切片；3D 视图用于观察整体与选层。'
      : `上为 y+，右为 x+。当前查看 Z=${state.layer} 的地形；角色仍在 Z=${PLAYER.z}，切层不改变角色位置。`;
  }

  function updateLegend() {
    legend.innerHTML = '';
    for (const [key, def] of Object.entries(TYPES)) {
      if (def.air) continue;
      const li = document.createElement('li');
      li.innerHTML = `<b style="--c:rgb(${def.rgb.join(',')})">${def.glyph}</b><span>${def.name}</span>`;
      legend.appendChild(li);
    }
  }

  function updateReadout() {
    viewReadout.textContent = `朝向 ${state.orientation}/4 · 等距 90° 档 · 正交`;
    autoButton.setAttribute('aria-pressed', String(state.autoRotate));
    autoButton.textContent = `自动旋转：${state.autoRotate ? '开' : '关'}`;
    if (compass) compass.textContent = '方位参考：+x ↘ 青边　+y ↙ 蓝灰边　+z ↑ 暖白边　｜ 90° 一档转动';
  }

  function resetView() {
    state.orientation = DEFAULT_ORIENTATION;
    state.yaw = state.orientation * 90;
    state.selected = null;
    pickInfo.textContent = '已重置到默认等距朝向。';
    updateReadout();
    render();
  }

  function setAuto(value) {
    state.autoRotate = Boolean(value);
    updateReadout();
  }

  function cellFromEvent(ev) {
    const rect = canvas.getBoundingClientRect();
    const col = clamp(Math.floor((ev.clientX - rect.left) / rect.width * COLS), 0, COLS - 1);
    const row = clamp(Math.floor((ev.clientY - rect.top) / rect.height * ROWS), 0, ROWS - 1);
    return { col, row };
  }

  function pick(ev) {
    const { col, row } = cellFromEvent(ev);
    const hit = state.lastFrameHits[row * COLS + col];
    if (!hit) {
      pickInfo.textContent = `(${col},${row}) 没有命中贴片。旋转朝向或点击一个可见方块面。`;
      return;
    }
    const def = TYPES[hit.type];
    state.selected = { ...hit };
    pickInfo.textContent = `命中 (x=${hit.x}, y=${hit.y}, z=${hit.z}) · ${def.name} [${hit.glyph}] · 面=${hit.face} · 双击把主层切到 Z=${hit.z}`;
  }

  // 简单自动转台：每 0.9 秒切到下一个 90° 朝向，而不是连续亚字符旋转。
  let lastAuto = performance.now();
  let lastTime = performance.now();
  function tick(now) {
    lastTime = now;
    if (state.autoRotate && !state.dragging && now - lastAuto > 900) {
      state.orientation = (state.orientation + 1) % 4;
      state.yaw = state.orientation * 90;
      lastAuto = now;
      updateReadout();
      render();
    }
    requestAnimationFrame(tick);
  }

  canvas.addEventListener('pointerdown', (ev) => {
    state.dragging = true;
    state.dragX = ev.clientX;
    state.dragY = ev.clientY;
    canvas.setPointerCapture(ev.pointerId);
    state.autoRotate = false;
    updateReadout();
  });
  canvas.addEventListener('pointermove', (ev) => {
    if (state.dragging) {
      const dx = ev.clientX - state.dragX;
      if (Math.abs(dx) >= 28) {
        state.orientation = (state.orientation + (dx > 0 ? 1 : 3)) % 4;
        state.yaw = state.orientation * 90;
        state.dragX = ev.clientX;
        updateReadout();
        render();
      }
      return;
    }
    const { col, row } = cellFromEvent(ev);
    const hit = state.lastFrameHits[row * COLS + col];
    if (hit) pickInfo.textContent = `悬停 (x=${hit.x}, y=${hit.y}, z=${hit.z}) · ${TYPES[hit.type].name} [${hit.glyph}]`;
  });
  canvas.addEventListener('pointerup', () => { state.dragging = false; });
  canvas.addEventListener('pointercancel', () => { state.dragging = false; });
  canvas.addEventListener('click', pick);
  canvas.addEventListener('dblclick', (ev) => {
    const { col, row } = cellFromEvent(ev);
    const hit = state.lastFrameHits[row * COLS + col];
    if (hit) {
      state.layer = hit.z;
      renderLayer();
      pickInfo.textContent = `已把主视图当前层切到 Z=${hit.z}（角色仍在 Z=${PLAYER.z}）。`;
    }
  });

  document.getElementById('reset-view').addEventListener('click', resetView);
  autoButton.addEventListener('click', () => setAuto(!state.autoRotate));
  const turnLeft = document.getElementById('turn-left');
  const turnRight = document.getElementById('turn-right');
  if (turnLeft) turnLeft.addEventListener('click', () => { state.orientation = (state.orientation + 3) % 4; state.yaw = state.orientation * 90; updateReadout(); render(); });
  if (turnRight) turnRight.addEventListener('click', () => { state.orientation = (state.orientation + 1) % 4; state.yaw = state.orientation * 90; updateReadout(); render(); });
  document.getElementById('layer-down').addEventListener('click', () => { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); });
  document.getElementById('layer-up').addEventListener('click', () => { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); });

  window.addEventListener('keydown', (ev) => {
    if (ev.target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(ev.target.tagName)) return;
    const key = ev.key;
    if (key === 'ArrowLeft') { state.orientation = (state.orientation + 3) % 4; state.yaw = state.orientation * 90; }
    else if (key === 'ArrowRight') { state.orientation = (state.orientation + 1) % 4; state.yaw = state.orientation * 90; }
    else if (key === '[') { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); }
    else if (key === ']') { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); }
    else if (key === 'r' || key === 'R') resetView();
    else if (key === ' ') { setAuto(!state.autoRotate); ev.preventDefault(); }
    else return;
    if (['ArrowLeft', 'ArrowRight'].includes(key)) {
      state.autoRotate = false;
      ev.preventDefault();
      updateReadout();
      render();
    }
  });

  buildSample();
  updateLegend();
  renderLayer();
  updateReadout();
  window.gmnhAsciiPrototype = {
    identity: IDENTITY,
    getState: () => ({
      yaw: state.orientation * 90, pitch: 30, distance: 18.5, autoRotate: state.autoRotate,
      orientation: state.orientation, layer: state.layer, frameMs: state.frameMs, frames: state.frames,
      cols: COLS, rows: ROWS, cellW: CELL_W, cellH: CELL_H, size: SIZE
    }),
    setAuto,
    setView(yaw) {
      state.autoRotate = false;
      state.orientation = ((Math.round(yaw / 90) % 4) + 4) % 4;
      state.yaw = state.orientation * 90;
      updateReadout();
      render();
    },
    setOrientation(q) {
      state.autoRotate = false;
      state.orientation = ((q % 4) + 4) % 4;
      state.yaw = state.orientation * 90;
      updateReadout();
      render();
    },
    setLayer(z) { state.layer = clamp(Math.floor(z), 0, SIZE - 1); renderLayer(); },
    hitAt(col, row) { const h = state.lastFrameHits[row * COLS + col]; return h ? { ...h } : null; },
    sampleAt(x, y, z) { return at(x, y, z); },
    visibleTypes() { return [...new Set(state.lastFrameHits.filter(Boolean).map((h) => h.type))]; },
    hitCount() { return state.lastFrameHits.filter(Boolean).length; },
    renderNow() { state.lastFrameHits.fill(null); render(); return state.frameMs; }
  };

  render();
  requestAnimationFrame(tick);
})();

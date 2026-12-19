(function () {
  'use strict';

  const SIZE = 7;
  const COLS = 47;
  const ROWS = 31;
  const CELL_W = 14;
  const CELL_H = 18;
  const LOGICAL_W = COLS * CELL_W;
  const LOGICAL_H = ROWS * CELL_H;
  const DEFAULT_YAW = 45;
  const DEFAULT_PITCH = 30;
  const DEFAULT_DISTANCE = 23;
  const MIN_PITCH = 15;
  const MAX_PITCH = 70;
  const MIN_DISTANCE = 16;
  const MAX_DISTANCE = 32;
  const PLAYER = { x: 3, y: 3, z: 3 };
  const IDENTITY = 'gmnh-7x7x7-sample-v1';

  const TYPES = {
    air: { glyph: ' ', name: '空', rgb: [0, 0, 0], air: true },
    grass: { glyph: '.', name: '草地', rgb: [103, 168, 117] },
    stone: { glyph: '#', name: '岩块', rgb: [156, 174, 185] },
    water: { glyph: '~', name: '水', rgb: [75, 171, 223] },
    lava: { glyph: '~', name: '熔岩', rgb: [255, 126, 65] },
    trunk: { glyph: '|', name: '树干', rgb: [160, 113, 70] },
    leaves: { glyph: 'T', name: '树冠', rgb: [96, 190, 112] },
    ladder: { glyph: 'H', name: '梯子', rgb: [242, 197, 104] },
    machine: { glyph: 'M', name: '机器', rgb: [246, 166, 70] }
  };

  const canvas = document.getElementById('cube');
  const ctx = canvas.getContext('2d');
  const viewReadout = document.getElementById('view-readout');
  const perfValue = document.getElementById('perf-value');
  const pickInfo = document.getElementById('pick-info');
  const zoomInput = document.getElementById('zoom');
  const zoomReadout = document.getElementById('zoom-readout');
  const autoButton = document.getElementById('toggle-auto');
  const layerValue = document.getElementById('layer-value');
  const layerGrid = document.getElementById('layer-grid');
  const legend = document.getElementById('legend');
  const state = {
    yaw: DEFAULT_YAW,
    pitch: DEFAULT_PITCH,
    distance: DEFAULT_DISTANCE,
    autoRotate: true,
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
  function put(x, y, z, type) {
    if (inCube(x, y, z)) volume[index(x, y, z)] = type;
  }
  function at(x, y, z) {
    return inCube(x, y, z) ? volume[index(x, y, z)] : 'air';
  }

  function buildSample() {
    // 地下石基与地表草地（z=0 石基，z=1 地表）。
    for (let y = 0; y < SIZE; y++) {
      for (let x = 0; x < SIZE; x++) {
        put(x, y, 0, 'stone');
        put(x, y, 1, 'grass');
      }
    }
    // 水塘（东北）与熔岩池（西北），都嵌在 z=1 地表上。
    for (let y = 4; y <= 5; y++) for (let x = 4; x <= 5; x++) put(x, y, 1, 'water');
    for (let y = 4; y <= 5; y++) for (let x = 0; x <= 1; x++) put(x, y, 1, 'lava');
    // 西北角 2×2、3 层高的石塔，加顶层盖板，提供明显的遮挡和侧面。
    for (let z = 2; z <= 4; z++) {
      for (let y = 0; y <= 1; y++) for (let x = 0; x <= 1; x++) put(x, y, z, 'stone');
    }
    for (let y = 0; y <= 1; y++) for (let x = 0; x <= 1; x++) put(x, y, 5, 'stone');
    // 东北角的树：树干在 z=2..3，树冠在 z=4..5。
    put(5, 5, 2, 'trunk');
    put(5, 5, 3, 'trunk');
    for (const [dx, dy] of [[0, 0], [1, 0], [-1, 0], [0, 1], [0, -1]]) {
      put(5 + dx, 5 + dy, 4, 'leaves');
    }
    put(5, 5, 5, 'leaves');
    // 梯子从地表通到 Z=4，在 @ 的南侧一格。
    for (let z = 1; z <= 4; z++) put(3, 4, z, 'ladder');
    // 2×2 机器，放在角色东南方的地表上。
    for (let y = 2; y <= 3; y++) for (let x = 4; x <= 5; x++) put(x, y, 2, 'machine');
    // 一层石盖板：从某些角度看会遮挡机器，转动后才露出来。
    put(4, 2, 4, 'stone');
    put(5, 2, 4, 'stone');
  }

  // 相机向量工具（没有第三方依赖）。
  const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
  const add = (a, b) => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
  const mul = (a, s) => [a[0] * s, a[1] * s, a[2] * s];
  const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const len = (a) => Math.hypot(a[0], a[1], a[2]);
  const norm = (a) => { const l = len(a) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
  const clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));
  const rad = (deg) => deg * Math.PI / 180;
  const CENTER = [SIZE / 2, SIZE / 2, SIZE / 2];
  const LIGHT = norm([0.35, -0.45, 0.82]);

  function camera() {
    const yaw = rad(state.yaw);
    const pitch = rad(state.pitch);
    const offset = [
      state.distance * Math.cos(pitch) * Math.sin(yaw),
      -state.distance * Math.cos(pitch) * Math.cos(yaw),
      state.distance * Math.sin(pitch)
    ];
    const eye = add(CENTER, offset);
    const forward = norm(sub(CENTER, eye));
    const right = norm(cross(forward, [0, 0, 1]));
    const up = norm(cross(right, forward));
    return { eye, forward, right, up };
  }

  function inside(x, y, z) { return x >= 0 && x < SIZE && y >= 0 && y < SIZE && z >= 0 && z < SIZE; }

  /** 从一个起点沿方向找首个非空体素；返回 {type,x,y,z,normal,t} 或 null。 */
  function castRay(origin, dir) {
    let tMin = 0;
    let tMax = Infinity;
    let enterAxis = -1;

    // 与 [0,SIZE]^3 包围盒求交。
    for (let axis = 0; axis < 3; axis++) {
      const o = origin[axis];
      const d = dir[axis];
      if (Math.abs(d) < 1e-10) {
        if (o < 0 || o > SIZE) return null;
        continue;
      }
      let t1 = (0 - o) / d;
      let t2 = (SIZE - o) / d;
      if (t1 > t2) { const tmp = t1; t1 = t2; t2 = tmp; }
      if (t1 > tMin) { tMin = t1; enterAxis = axis; }
      if (t2 < tMax) tMax = t2;
      if (tMin > tMax) return null;
    }

    let t = tMin + 1e-4;
    const px = origin[0] + dir[0] * t;
    const py = origin[1] + dir[1] * t;
    const pz = origin[2] + dir[2] * t;
    let x = clamp(Math.floor(px), 0, SIZE - 1);
    let y = clamp(Math.floor(py), 0, SIZE - 1);
    let z = clamp(Math.floor(pz), 0, SIZE - 1);
    const stepX = dir[0] >= 0 ? 1 : -1;
    const stepY = dir[1] >= 0 ? 1 : -1;
    const stepZ = dir[2] >= 0 ? 1 : -1;
    const deltaX = Math.abs(dir[0]) < 1e-10 ? Infinity : Math.abs(1 / dir[0]);
    const deltaY = Math.abs(dir[1]) < 1e-10 ? Infinity : Math.abs(1 / dir[1]);
    const deltaZ = Math.abs(dir[2]) < 1e-10 ? Infinity : Math.abs(1 / dir[2]);
    let maxX = Math.abs(dir[0]) < 1e-10 ? Infinity : ((stepX > 0 ? x + 1 : x) - origin[0]) / dir[0];
    let maxY = Math.abs(dir[1]) < 1e-10 ? Infinity : ((stepY > 0 ? y + 1 : y) - origin[1]) / dir[1];
    let maxZ = Math.abs(dir[2]) < 1e-10 ? Infinity : ((stepZ > 0 ? z + 1 : z) - origin[2]) / dir[2];
    let normal = [0, 0, 0];
    if (enterAxis >= 0) normal[enterAxis] = -Math.sign(dir[enterAxis]) || 1;

    let guard = 0;
    while (inside(x, y, z) && guard++ < 100) {
      const type = at(x, y, z);
      if (type !== 'air') return { type, x, y, z, normal, t };
      if (maxX <= maxY && maxX <= maxZ) {
        x += stepX; t = maxX; maxX += deltaX; normal = [-stepX, 0, 0];
      } else if (maxY <= maxZ) {
        y += stepY; t = maxY; maxY += deltaY; normal = [0, -stepY, 0];
      } else {
        z += stepZ; t = maxZ; maxZ += deltaZ; normal = [0, 0, -stepZ];
      }
    }
    return null;
  }

  function shadeColor(typeDef, normal, depth) {
    const light = Math.max(0, dot(normal, LIGHT));
    let shade = 0.55 + 0.55 * light;
    // 近处亮、远处略暗；face normal 是最主要的立体线索。
    shade *= 0.84 + 0.16 * clamp(1 - (depth - 7) / 15, 0, 1);
    const [r, g, b] = typeDef.rgb;
    return `rgb(${Math.round(clamp(r * shade, 0, 255))},${Math.round(clamp(g * shade, 0, 255))},${Math.round(clamp(b * shade, 0, 255))})`;
  }

  function render() {
    const t0 = performance.now();
    const cam = camera();
    const tanHalfFov = Math.tan(rad(18));
    const aspect = LOGICAL_W / LOGICAL_H;
    const hits = new Array(COLS * ROWS).fill(null);

    ctx.setTransform(canvas.width / LOGICAL_W, 0, 0, canvas.height / LOGICAL_H, 0, 0);
    ctx.fillStyle = '#061014';
    ctx.fillRect(0, 0, LOGICAL_W, LOGICAL_H);
    // 一个很淡的网格背景让字符格看起来有秩序，不抢字形。
    ctx.fillStyle = 'rgba(64,100,100,.10)';
    for (let r = 0; r < ROWS; r++) {
      for (let c = 0; c < COLS; c++) {
        if ((r + c) % 2 === 0) ctx.fillRect(c * CELL_W, r * CELL_H, CELL_W, CELL_H);
      }
    }

    for (let row = 0; row < ROWS; row++) {
      for (let col = 0; col < COLS; col++) {
        const u = (((col + 0.5) / COLS) * 2 - 1) * aspect * tanHalfFov;
        const v = (1 - ((row + 0.5) / ROWS) * 2) * tanHalfFov;
        const dir = norm(add(add(cam.forward, mul(cam.right, u)), mul(cam.up, v)));
        const hit = castRay(cam.eye, dir);
        hits[row * COLS + col] = hit;
        if (!hit) continue;
        const def = TYPES[hit.type];
        const isInnerFace = normalIsVisible(hit.normal, dir);
        if (!isInnerFace) continue;
        ctx.font = '16px "Cascadia Mono", "Consolas", "Liberation Mono", monospace';
        ctx.textAlign = 'center';
        ctx.textBaseline = 'middle';
        ctx.fillStyle = shadeColor(def, hit.normal, hit.t);
        ctx.fillText(def.glyph, (col + 0.5) * CELL_W, (row + 0.5) * CELL_H + 0.5);
      }
    }

    // 边沿提亮：在深度跳变/轮廓处把字符换成更亮的白色，让体素边界更清楚；
    // 语义字形保持不变，不做屏幕空间亮度映射。
    ctx.font = '700 16px "Cascadia Mono", "Consolas", "Liberation Mono", monospace';
    for (let row = 0; row < ROWS; row++) {
      for (let col = 0; col < COLS; col++) {
        const hit = hits[row * COLS + col];
        if (!hit) continue;
        const neighbors = [
          row > 0 ? hits[(row - 1) * COLS + col] : null,
          row < ROWS - 1 ? hits[(row + 1) * COLS + col] : null,
          col > 0 ? hits[row * COLS + col - 1] : null,
          col < COLS - 1 ? hits[row * COLS + col + 1] : null
        ];
        const isEdge = neighbors.some((n) => !n || n.type !== hit.type || Math.abs(n.t - hit.t) > 0.8
          || n.x !== hit.x || n.y !== hit.y || n.z !== hit.z);
        if (!isEdge) continue;
        const def = TYPES[hit.type];
        ctx.fillStyle = 'rgba(240,248,230,.40)';
        ctx.fillText(def.glyph, (col + 0.5) * CELL_W, (row + 0.5) * CELL_H + 0.5);
      }
    }

    // @ 永远在屏幕中心，以反色方块盖在 3D 结果之上；中心本身就是角色体素。
    const centerCol = (COLS - 1) / 2;
    const centerRow = (ROWS - 1) / 2;
    ctx.fillStyle = '#f1c56a';
    ctx.fillRect(centerCol * CELL_W + 1, centerRow * CELL_H + 1, CELL_W - 2, CELL_H - 2);
    ctx.strokeStyle = '#fff3c4';
    ctx.lineWidth = 1;
    ctx.strokeRect(centerCol * CELL_W + 0.5, centerRow * CELL_H + 0.5, CELL_W - 1, CELL_H - 1);
    ctx.fillStyle = '#131609';
    ctx.font = '900 18px "Cascadia Mono", "Consolas", monospace';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText('@', (centerCol + 0.5) * CELL_W, (centerRow + 0.5) * CELL_H + 0.5);

    state.lastFrameHits = hits;
    state.frameMs = performance.now() - t0;
    state.frames++;
    perfValue.textContent = `${state.frameMs.toFixed(1)} ms（${(1000 / Math.max(1, state.frameMs - 0)).toFixed(0)} fps 估算）`;
  }

  function normalIsVisible(normal, dir) {
    return dot(normal, dir) < -1e-6;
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
    viewReadout.textContent = `yaw ${Math.round(state.yaw)}° · pitch ${Math.round(state.pitch)}° · 半径 ${state.distance.toFixed(1)}`;
    zoomInput.value = String(state.distance);
    zoomReadout.textContent = state.distance.toFixed(1);
    autoButton.setAttribute('aria-pressed', String(state.autoRotate));
    autoButton.textContent = `自动旋转：${state.autoRotate ? '开' : '关'}`;
  }

  function resetView() {
    state.yaw = DEFAULT_YAW;
    state.pitch = DEFAULT_PITCH;
    state.distance = DEFAULT_DISTANCE;
    state.selected = null;
    pickInfo.textContent = '已重置到默认视角（45° yaw / 30° pitch）。';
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
      pickInfo.textContent = `(${col},${row}) 没有命中体素。拖动旋转或点另一个位置。`;
      return;
    }
    const def = TYPES[hit.type];
    state.selected = { ...hit };
    pickInfo.textContent = `命中 (x=${hit.x}, y=${hit.y}, z=${hit.z}) · ${def.name} [${def.glyph}] · 双击把主层切到 Z=${hit.z}`;
  }

  let lastTime = performance.now();
  let lastPerf = performance.now();
  function tick(now) {
    const dt = Math.min(0.05, (now - lastTime) / 1000);
    lastTime = now;
    if (state.autoRotate && !state.dragging) {
      state.yaw = (state.yaw + dt * 18) % 360;
      updateReadout();
    }
    render();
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
      const dy = ev.clientY - state.dragY;
      state.dragX = ev.clientX;
      state.dragY = ev.clientY;
      state.yaw = (state.yaw + dx * 0.35 + 360) % 360;
      state.pitch = clamp(state.pitch + dy * 0.25, MIN_PITCH, MAX_PITCH);
      updateReadout();
      return;
    }
    const { col, row } = cellFromEvent(ev);
    const hit = state.lastFrameHits[row * COLS + col];
    if (hit) pickInfo.textContent = `悬停 (x=${hit.x}, y=${hit.y}, z=${hit.z}) · ${TYPES[hit.type].name} [${TYPES[hit.type].glyph}]`;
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
  canvas.addEventListener('wheel', (ev) => {
    ev.preventDefault();
    state.distance = clamp(state.distance + Math.sign(ev.deltaY) * 0.5, MIN_DISTANCE, MAX_DISTANCE);
    updateReadout();
  }, { passive: false });

  document.getElementById('reset-view').addEventListener('click', resetView);
  autoButton.addEventListener('click', () => setAuto(!state.autoRotate));
  zoomInput.addEventListener('input', () => {
    state.distance = clamp(parseFloat(zoomInput.value), MIN_DISTANCE, MAX_DISTANCE);
    updateReadout();
  });
  document.getElementById('layer-down').addEventListener('click', () => { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); });
  document.getElementById('layer-up').addEventListener('click', () => { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); });

  window.addEventListener('keydown', (ev) => {
    if (ev.target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(ev.target.tagName)) return;
    const key = ev.key;
    if (key === 'ArrowLeft') state.yaw = (state.yaw - 5 + 360) % 360;
    else if (key === 'ArrowRight') state.yaw = (state.yaw + 5) % 360;
    else if (key === 'ArrowUp') state.pitch = clamp(state.pitch + 3, MIN_PITCH, MAX_PITCH);
    else if (key === 'ArrowDown') state.pitch = clamp(state.pitch - 3, MIN_PITCH, MAX_PITCH);
    else if (key === '[') { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); }
    else if (key === ']') { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); }
    else if (key === 'r' || key === 'R') resetView();
    else if (key === ' ') { setAuto(!state.autoRotate); ev.preventDefault(); }
    else return;
    if (['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(key)) {
      state.autoRotate = false;
      ev.preventDefault();
    }
    updateReadout();
  });

  buildSample();
  updateLegend();
  renderLayer();
  updateReadout();
  // 保留一个稳定的测试入口，便于 Playwright 无头验收与截图。
  window.gmnhAsciiPrototype = {
    identity: IDENTITY,
    getState: () => ({
      yaw: state.yaw, pitch: state.pitch, distance: state.distance, autoRotate: state.autoRotate,
      layer: state.layer, frameMs: state.frameMs, frames: state.frames,
      cols: COLS, rows: ROWS, cellW: CELL_W, cellH: CELL_H, size: SIZE
    }),
    setAuto,
    setView(yaw, pitch, distance) {
      state.autoRotate = false;
      state.yaw = ((yaw % 360) + 360) % 360;
      state.pitch = clamp(pitch, MIN_PITCH, MAX_PITCH);
      if (typeof distance === 'number') state.distance = clamp(distance, MIN_DISTANCE, MAX_DISTANCE);
      updateReadout();
      render();
    },
    setLayer(z) { state.layer = clamp(Math.floor(z), 0, SIZE - 1); renderLayer(); },
    hitAt(col, row) { const h = state.lastFrameHits[row * COLS + col]; return h ? { ...h } : null; },
    sampleAt(x, y, z) { return at(x, y, z); },
    visibleTypes() { return [...new Set(state.lastFrameHits.filter(Boolean).map((h) => h.type))]; },
    hitCount() { return state.lastFrameHits.filter(Boolean).length; },
    renderNow() { render(); return state.frameMs; }
  };

  requestAnimationFrame(tick);
})();

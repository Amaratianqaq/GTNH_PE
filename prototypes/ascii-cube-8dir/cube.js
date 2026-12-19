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
  // 8向中穿插的 4 个“正面两面”朝向：顶面矩形 6×3 格，正面矩形 6×3 格。
  const A_CARDINAL = 6;
  const B_CARDINAL = 3;
  const H_CARDINAL = 3;
  const ORIGIN_COL_CARDINAL = 9;
  const ORIGIN_ROW_CARDINAL = 26;
  const PLAYER = { x: 3, y: 3, z: 3 };
  const IDENTITY = 'gmnh-7x7x7-8dir-shaded-glyph-tiles-v4';
  const DEFAULT_DIRECTION = 0;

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
    direction: DEFAULT_DIRECTION,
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
  const CARD_TOP_TEMPLATE = makeTemplate(
    (c, r) => c >= 0 && c < A_CARDINAL && r >= 0 && r < B_CARDINAL,
    0, A_CARDINAL - 1, 0, B_CARDINAL - 1);
  const CARD_FRONT_TEMPLATE = makeTemplate(
    (c, r) => c >= 0 && c < A_CARDINAL && r >= B_CARDINAL && r < B_CARDINAL + H_CARDINAL,
    0, A_CARDINAL - 1, B_CARDINAL, B_CARDINAL + H_CARDINAL - 1);

  // v4 的“阴影色变”：面朝向决定基色档位（顶面亮、+x 中、+y/正面暗），
  // 并在同一张面贴片内再做上亮下暗的渐变。边界因此同时有字形差异与明暗差异。
  function faceStyle(typeDef, kind, diagonal, cell) {
    let base;
    if (kind === 'top') base = 1.10;
    else if (kind === 'u') base = 0.82;
    else if (kind === 'front') base = 0.86;
    else base = 0.62;

    let gradient;
    if (kind === 'top') {
      const maxR = diagonal ? 2 * T : B_CARDINAL - 1;
      gradient = 1.10 - 0.18 * clamp(cell.dr / maxR, 0, 1);
    } else {
      const start = diagonal ? T : B_CARDINAL;
      const span = diagonal ? T + H : H_CARDINAL;
      gradient = 1.05 - 0.25 * clamp((cell.dr - start) / span, 0, 1);
    }
    const shade = base * gradient;
    const [r, g, b] = typeDef.rgb;
    const fill = `rgb(${Math.round(clamp(r * shade, 0, 255))},${Math.round(clamp(g * shade, 0, 255))},${Math.round(clamp(b * shade, 0, 255))})`;
    // 边框也跟随面/高度的阴影档位，只保留色相区分：这样暗面不是“同样亮的白边”。
    const baseBorder = kind === 'top' ? [246, 224, 166]
      : kind === 'u' || kind === 'front' ? [155, 218, 203] : [137, 164, 188];
    const borderShade = clamp(shade * 1.04, 0, 1.08);
    const borderRgb = baseBorder.map((v) => Math.round(clamp(v * borderShade, 0, 255)));
    return { fill, borderAlpha: clamp(0.56 + 0.34 * shade, 0.62, 0.96), borderRgb };
  }

  function orientedAt(u, v, z, q) {
    if (z < 0 || z >= SIZE || u < 0 || u >= SIZE || v < 0 || v >= SIZE) return 'air';
    const [x, y] = fromView(u, v, q);
    return at(x, y, z);
  }

  function directionInfo(direction) {
    const d = ((direction % 8) + 8) % 8;
    return { direction: d, diagonal: d % 2 === 0, q: Math.floor(d / 2) };
  }
  function projectFor(u, v, z, diagonal) {
    if (diagonal) return [ORIGIN_COL + (u - v) * S, ORIGIN_ROW + (u + v) * T - z * H];
    return [ORIGIN_COL_CARDINAL + u * A_CARDINAL, ORIGIN_ROW_CARDINAL + v * B_CARDINAL - z * H_CARDINAL];
  }

  function render() {
    const t0 = performance.now();
    state.lastFrameHits.fill(null);
    const info = directionInfo(state.direction);
    const diagonal = info.diagonal;
    const q = info.q;
    const normalTop = [0, 0, 1];
    const normalU = [1, 0, 0];
    const normalV = [0, 1, 0];
    const normalFront = [0, 1, 0];

    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.fillStyle = '#061014';
    ctx.fillRect(0, 0, LOGICAL_W, LOGICAL_H);

    // 先收集可见面，再从远到近覆盖到字符缓冲。面是看不见的四边形；
    // 贴上去的每个字符都由固定形状的顶面/侧面模板决定。
    // 8 向 = 4 个等距三面朝向 + 4 个正面两面朝向，交替排成 45° 一档。
    const faces = [];
    for (let z = 0; z < SIZE; z++) {
      for (let v = 0; v < SIZE; v++) {
        for (let u = 0; u < SIZE; u++) {
          if (orientedAt(u, v, z, q) === 'air') continue;
          if (orientedAt(u, v, z + 1, q) === 'air') {
            faces.push({ kind: 'top', u, v, z, depth: diagonal ? u + v + z + 1.0 : v + z + 0.7 });
          }
          if (diagonal) {
            if (orientedAt(u + 1, v, z, q) === 'air') {
              faces.push({ kind: 'u', u, v, z, depth: u + v + z + 0.8 });
            }
            if (orientedAt(u, v + 1, z, q) === 'air') {
              faces.push({ kind: 'v', u, v, z, depth: u + v + z + 0.7 });
            }
          } else if (orientedAt(u, v + 1, z, q) === 'air') {
            faces.push({ kind: 'front', u, v, z, depth: v + z + 0.8 });
          }
        }
      }
    }
    faces.sort((a, b) => a.depth - b.depth);

    const buffer = new Array(COLS * ROWS).fill(null);
    for (const face of faces) {
      const type = orientedAt(face.u, face.v, face.z, q);
      const def = TYPES[type];
      const [baseC, baseR] = projectFor(face.u, face.v, face.z + 1, diagonal);
      let template;
      if (diagonal) template = face.kind === 'top' ? TOP_TEMPLATE : face.kind === 'u' ? U_TEMPLATE : V_TEMPLATE;
      else template = face.kind === 'top' ? CARD_TOP_TEMPLATE : CARD_FRONT_TEMPLATE;
      const normal = face.kind === 'top' ? normalTop : face.kind === 'u' ? normalU : face.kind === 'front' ? normalFront : normalV;
      const [ox, oy] = fromView(face.u, face.v, q);
      for (const t of template) {
        const col = baseC + t.dc;
        const row = baseR + t.dr;
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) continue;
        const style = faceStyle(def, face.kind, diagonal, t);
        const borderColor = `rgba(${style.borderRgb[0]},${style.borderRgb[1]},${style.borderRgb[2]},${style.borderAlpha.toFixed(3)})`;
        const idx = row * COLS + col;
        buffer[idx] = { glyph: t.border ? t.glyph : def.glyph, color: t.border ? borderColor : style.fill, border: t.border };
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

    // 角色 @：体积中心 + 反色块。
    let centerCol;
    let centerRow;
    if (diagonal) {
      centerCol = ORIGIN_COL;
      centerRow = Math.round(ORIGIN_ROW + 3.5 * 2 * T - 3.5 * H);
    } else {
      centerCol = Math.round(ORIGIN_COL_CARDINAL + 3.5 * A_CARDINAL);
      centerRow = Math.round(ORIGIN_ROW_CARDINAL + 3.5 * B_CARDINAL - 3.5 * H_CARDINAL);
    }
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

  function arrowFor(dx, dy) {
    const arrows = ['→', '↘', '↓', '↙', '←', '↖', '↑', '↗'];
    const idx = ((Math.round(Math.atan2(dy, dx) / (Math.PI / 4)) % 8) + 8) % 8;
    return arrows[idx];
  }
  function axisArrow(axis, info) {
    // 把原始世界 +x / +y 的方向向量经过当前 view 旋转与投影后变成屏幕箭头。
    const [u0, v0] = toView(0, 0, info.q);
    const [u1, v1] = axis === 0 ? toView(1, 0, info.q) : toView(0, 1, info.q);
    if (info.diagonal) {
      return arrowFor(((u1 - u0) - (v1 - v0)) * S, ((u1 - u0) + (v1 - v0)) * T);
    }
    return arrowFor((u1 - u0) * A_CARDINAL, (v1 - v0) * B_CARDINAL);
  }
  function stepDirection(delta) {
    state.direction = ((state.direction + delta) % 8 + 8) % 8;
    updateReadout();
    render();
  }

  function updateReadout() {
    const info = directionInfo(state.direction);
    viewReadout.textContent = `朝向 ${state.direction + 1}/8 · ${info.diagonal ? '等距三面' : '正面两面'} · 45° 一档`;
    autoButton.setAttribute('aria-pressed', String(state.autoRotate));
    autoButton.textContent = `自动旋转：${state.autoRotate ? '开' : '关'}`;
    if (compass) {
      const shadow = info.diagonal ? '顶面亮 · 右侧面中 · 左侧面暗' : '顶面亮 · 正面中暗';
      compass.textContent = `方位：+x ${axisArrow(0, info)}　+y ${axisArrow(1, info)}　+z ↑　｜ 阴影：${shadow}`;
    }
  }

  function resetView() {
    state.direction = DEFAULT_DIRECTION;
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

  // 简单自动转台：每 0.9 秒切到下一个 45° 朝向，而不是连续亚字符旋转。
  let lastAuto = performance.now();
  let lastTime = performance.now();
  function tick(now) {
    lastTime = now;
    if (state.autoRotate && !state.dragging && now - lastAuto > 900) {
      state.direction = (state.direction + 1) % 8;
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
        state.direction = ((state.direction + (dx > 0 ? 1 : -1)) % 8 + 8) % 8;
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
  if (turnLeft) turnLeft.addEventListener('click', () => stepDirection(-1));
  if (turnRight) turnRight.addEventListener('click', () => stepDirection(1));
  document.getElementById('layer-down').addEventListener('click', () => { state.layer = clamp(state.layer - 1, 0, SIZE - 1); renderLayer(); });
  document.getElementById('layer-up').addEventListener('click', () => { state.layer = clamp(state.layer + 1, 0, SIZE - 1); renderLayer(); });

  window.addEventListener('keydown', (ev) => {
    if (ev.target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(ev.target.tagName)) return;
    const key = ev.key;
    if (key === 'ArrowLeft') { state.direction = (state.direction + 7) % 8; }
    else if (key === 'ArrowRight') { state.direction = (state.direction + 1) % 8; }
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
      yaw: state.direction * 45, pitch: 30, distance: 18.5, autoRotate: state.autoRotate,
      direction: state.direction, diagonal: directionInfo(state.direction).diagonal,
      layer: state.layer, frameMs: state.frameMs, frames: state.frames,
      cols: COLS, rows: ROWS, cellW: CELL_W, cellH: CELL_H, size: SIZE
    }),
    setAuto,
    setDirection(d) {
      state.autoRotate = false;
      state.direction = ((Math.floor(d) % 8) + 8) % 8;
      updateReadout();
      render();
    },
    setView(yaw) {
      state.autoRotate = false;
      state.direction = ((Math.round(yaw / 45) % 8) + 8) % 8;
      updateReadout();
      render();
    },
    setOrientation(q) {
      this.setDirection(Math.floor(q) * 2);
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

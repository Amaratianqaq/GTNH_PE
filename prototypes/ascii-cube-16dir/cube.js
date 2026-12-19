(function () {
  'use strict';

  // v6：完整16个22.5°方位，全部三面可见。
  // S=对称等距，A/B=偏斜三面，C=近正面仍露窄侧面的三面（专用于0/90/180/270°）。
  // 4 种基向量 × 4 个90°旋转 = 16 个视角；没有两面网格视角。
  // 几何是看不见的：只保留投影函数；看见的每个字符来自方块面的固定贴片。
  const SIZE = 7;
  const COLS = 59;
  const ROWS = 54;
  const CELL_W = 12;
  const CELL_H = 15;
  const LOGICAL_W = COLS * CELL_W;
  const LOGICAL_H = ROWS * CELL_H;
  const H = 3;            // 一层方块的高度（字符行）
  // bx / by 是一个方块顶面两条邻边在字符格上的基向量（列, 行）。
  // ox / oy 让整个 7³ 立方的投影在本 59×54 画布中居中。
  const STYLES = {
    S: { name: '等距三面', bx: [4, 2], by: [-4, 2], ox: 29, oy: 23 },
    A: { name: '偏斜三面 A', bx: [5, 1], by: [-2, 3], ox: 19, oy: 23 },
    B: { name: '偏斜三面 B', bx: [2, 3], by: [-5, 1], ox: 40, oy: 23 },
    // C：接近正面（像正对 3/6/9/12 点），但保留 3 格宽的窄侧面 + 7 格宽的正面，仍能读出立体。
    C: { name: '近正面三面', bx: [6, 1], by: [-2, 2], ox: 15, oy: 27 }
  };
  for (const style of Object.values(STYLES)) {
    // 与三个投影基向量都正交的相机深度向量；用来从远到近排序面。
    style.depth = [-style.by[0], style.bx[0], 0];
    style.depth[2] = (style.depth[0] * style.bx[1] + style.depth[1] * style.by[1]) / H;
  }
  // 16 个 22.5° 方位（mark 0..15），顺序从45°开始，每一档只转22.5°：
  // 45,67.5,90,112.5,...,337.5,0,22.5（0/90/180/270由近正面三面C负责）。
  const MARKS = [2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 0, 1];
  const PLAYER = { x: 3, y: 3, z: 3 };
  const IDENTITY = 'gmnh-7x7x7-16dir-allthree-shaded-tiles-v6';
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

  // ---------- 规则字形贴片 ----------
  // 一个面先由它的投影四边形定义；多边形内部格用材质字形，周界格用 + - | / \。
  // 这是固定的“面贴片”模板，不再按每格射线命中后的邻域亮度提亮。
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
  function makeTemplate(inside) {
    const cells = [];
    const mask = new Map();
    // 三种基向量的面模板都落在这个范围内；每面只算一次。
    for (let r = -5; r <= 16; r++) {
      for (let c = -16; c <= 16; c++) {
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

  // 每个三面视角的基向量 (bx,by) 定义顶面平行四边形，+u/+v 侧面由它和高度 H 生成。
  // 16 个朝向共用四种基：S 对称等距，A/B 两个偏斜三面，C 近正面三面。
  for (const style of Object.values(STYLES)) {
    const bx = style.bx;
    const by = style.by;
    style.templates = {
      top: makeTemplate((c, r) => inParallelogram(c, r, [0, 0], bx, by)),
      u: makeTemplate((c, r) => inParallelogram(c, r, bx, by, [0, H])),
      v: makeTemplate((c, r) => inParallelogram(c, r, by, bx, [0, H]))
    };
    for (const kind of ['top', 'u', 'v']) {
      const drs = style.templates[kind].map((cell) => cell.dr);
      style.rowMin = style.rowMin || {};
      style.rowMax = style.rowMax || {};
      style.rowMin[kind] = Math.min(...drs);
      style.rowMax[kind] = Math.max(...drs);
    }
  }

  // v4/v5 的“阴影色变”：面朝向决定基色档位（顶面亮、+u 中、+v 暗），
  // 并在同一张面贴片内按模板局部高度做上亮下暗的渐变。
  function faceStyle(typeDef, kind, style, cell) {
    let base;
    if (kind === 'top') base = 1.10;
    else if (kind === 'u') base = 0.82;
    else base = 0.62;
    const span = Math.max(1, style.rowMax[kind] - style.rowMin[kind]);
    const progress = clamp((cell.dr - style.rowMin[kind]) / span, 0, 1);
    const gradient = kind === 'top' ? 1.10 - 0.18 * progress : 1.08 - 0.28 * progress;
    const shade = base * gradient;
    const [r, g, b] = typeDef.rgb;
    const fill = `rgb(${Math.round(clamp(r * shade, 0, 255))},${Math.round(clamp(g * shade, 0, 255))},${Math.round(clamp(b * shade, 0, 255))})`;
    // 边框也跟随面/高度的阴影档位，只保留色相区分：这样暗面不是“同样亮的白边”。
    const baseBorder = kind === 'top' ? [246, 224, 166]
      : kind === 'u' ? [155, 218, 203] : [137, 164, 188];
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
    const d = ((direction % 16) + 16) % 16;
    const mark = MARKS[d];
    const rem = mark % 4;
    const styleKey = rem === 0 ? 'C' : rem === 1 ? 'A' : rem === 2 ? 'S' : 'B';
    return {
      direction: d, mark, angle: mark * 22.5,
      styleKey, style: STYLES[styleKey], q: Math.floor(mark / 4)
    };
  }
  function projectFor(u, v, z, style) {
    return [
      style.ox + u * style.bx[0] + v * style.by[0],
      style.oy + u * style.bx[1] + v * style.by[1] - z * H
    ];
  }

  function render() {
    const t0 = performance.now();
    state.lastFrameHits.fill(null);
    const info = directionInfo(state.direction);
    const style = info.style;
    const q = info.q;
    const normalTop = [0, 0, 1];
    const normalU = [1, 0, 0];
    const normalV = [0, 1, 0];

    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.fillStyle = '#061014';
    ctx.fillRect(0, 0, LOGICAL_W, LOGICAL_H);

    // 先收集可见面，再从远到近覆盖到字符缓冲。面是看不见的四边形；
    // 贴上去的每个字符都由固定形状的顶面/侧面模板决定。
    // 16 向 = 4 个对称等距三面 + 8 个偏斜三面 + 4 个近正面三面；
    // 3/6/9/12 正轴向也保留，但改用 C 基保留窄侧面，不再是两面网格。
    // 深度用该基向量对应的相机方向计算，不能再用 u+v+z（偏斜投影下会排错遮挡）。
    const faces = [];
    for (let z = 0; z < SIZE; z++) {
      for (let v = 0; v < SIZE; v++) {
        for (let u = 0; u < SIZE; u++) {
          if (orientedAt(u, v, z, q) === 'air') continue;
          if (orientedAt(u, v, z + 1, q) === 'air') {
            faces.push({
              kind: 'top', u, v, z,
              depth: style.depth[0] * (u + 0.5) + style.depth[1] * (v + 0.5) + style.depth[2] * (z + 1)
            });
          }
          if (orientedAt(u + 1, v, z, q) === 'air') {
            faces.push({
              kind: 'u', u, v, z,
              depth: style.depth[0] * (u + 1) + style.depth[1] * (v + 0.5) + style.depth[2] * (z + 0.5)
            });
          }
          if (orientedAt(u, v + 1, z, q) === 'air') {
            faces.push({
              kind: 'v', u, v, z,
              depth: style.depth[0] * (u + 0.5) + style.depth[1] * (v + 1) + style.depth[2] * (z + 0.5)
            });
          }
        }
      }
    }
    faces.sort((a, b) => a.depth - b.depth);

    const buffer = new Array(COLS * ROWS).fill(null);
    for (const face of faces) {
      const type = orientedAt(face.u, face.v, face.z, q);
      const def = TYPES[type];
      const [baseC, baseR] = projectFor(face.u, face.v, face.z + 1, style);
      const template = style.templates[face.kind];
      const normal = face.kind === 'top' ? normalTop : face.kind === 'u' ? normalU : normalV;
      const [ox, oy] = fromView(face.u, face.v, q);
      for (const t of template) {
        const col = baseC + t.dc;
        const row = baseR + t.dr;
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) continue;
        const faceLook = faceStyle(def, face.kind, style, t);
        const borderColor = `rgba(${faceLook.borderRgb[0]},${faceLook.borderRgb[1]},${faceLook.borderRgb[2]},${faceLook.borderAlpha.toFixed(3)})`;
        const idx = row * COLS + col;
        buffer[idx] = { glyph: t.border ? t.glyph : def.glyph, color: t.border ? borderColor : faceLook.fill, border: t.border };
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

    // 角色 @：体积中心 + 反色块（不同偏斜基向量的中心不同）。
    const centerCol = Math.round(style.ox + 3.5 * (style.bx[0] + style.by[0]));
    const centerRow = Math.round(style.oy + 3.5 * (style.bx[1] + style.by[1]) - 3.5 * H);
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
    const du = u1 - u0;
    const dv = v1 - v0;
    return arrowFor(du * info.style.bx[0] + dv * info.style.by[0],
      du * info.style.bx[1] + dv * info.style.by[1]);
  }
  function stepDirection(delta) {
    state.direction = ((state.direction + delta) % 16 + 16) % 16;
    updateReadout();
    render();
  }

  function updateReadout() {
    const info = directionInfo(state.direction);
    const angleText = Number.isInteger(info.angle) ? String(info.angle) : info.angle.toFixed(1);
    viewReadout.textContent = `朝向 ${state.direction + 1}/16 · ${angleText}° · ${info.style.name}`;
    autoButton.setAttribute('aria-pressed', String(state.autoRotate));
    autoButton.textContent = `自动旋转：${state.autoRotate ? '开' : '关'}`;
    if (compass) {
      compass.textContent = `方位：+x ${axisArrow(0, info)}　+y ${axisArrow(1, info)}　+z ↑　｜ 阴影：顶面亮 · 两侧面一明一暗`;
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

  // 简单自动转台：每 0.9 秒切到下一个非轴向角度（相邻档 22.5° 或 45°）。
  let lastAuto = performance.now();
  let lastTime = performance.now();
  function tick(now) {
    lastTime = now;
    if (state.autoRotate && !state.dragging && now - lastAuto > 900) {
      state.direction = (state.direction + 1) % 16;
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
        state.direction = ((state.direction + (dx > 0 ? 1 : -1)) % 16 + 16) % 16;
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
    if (key === 'ArrowLeft') { state.direction = (state.direction + 15) % 16; }
    else if (key === 'ArrowRight') { state.direction = (state.direction + 1) % 16; }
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
      yaw: directionInfo(state.direction).angle, pitch: 30, distance: 18.5, autoRotate: state.autoRotate,
      direction: state.direction, angle: directionInfo(state.direction).angle,
      style: directionInfo(state.direction).styleKey,
      layer: state.layer, frameMs: state.frameMs, frames: state.frames,
      cols: COLS, rows: ROWS, cellW: CELL_W, cellH: CELL_H, size: SIZE
    }),
    setAuto,
    setDirection(d) {
      state.autoRotate = false;
      state.direction = ((Math.floor(d) % 16) + 16) % 16;
      updateReadout();
      render();
    },
    setView(yaw) {
      state.autoRotate = false;
      const target = ((yaw % 360) + 360) % 360;
      let best = 0;
      let bestDiff = Infinity;
      for (let i = 0; i < 16; i++) {
        const a = directionInfo(i).angle;
        const diff = Math.abs(((a - target + 540) % 360) - 180);
        if (diff < bestDiff) { bestDiff = diff; best = i; }
      }
      state.direction = best;
      updateReadout();
      render();
    },
    setOrientation(q) {
      this.setDirection(Math.floor(q) * 4);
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

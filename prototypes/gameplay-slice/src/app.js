(function (root) {
  'use strict';
  const G = root.GMNH;
  const tables = new G.GameTables({ items: G.itemSeed, recipes: G.recipeSeed, multiblocks: G.multiblockSeed });
  G.tables = tables;
  const library = G.BlockLibrary;
  const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  const rgb = (c) => `rgb(${c[0]},${c[1]},${c[2]})`;
  const ROLE = G.ROLE_LABELS;

  let world = new G.StoneWorld();
  let viewZ = world.player.z;
  let inventory = createStartingInventory();
  let verticalMode = 'grounded'; // grounded | apex | falling
  let apexUntil = 0;
  let nextFallAt = 0;
  let backpackOpen = true;
  let hover = null;
  let found = [];
  let activeTab = 'game';
  let selectedBlock = null;
  const MAP_W = 512, MAP_H = 384;
  const asciiMap = document.getElementById('ascii-map');
  const actx = asciiMap.getContext('2d');
  const previewCanvas = document.getElementById('preview');
  const preview = new G.PixelPreview(previewCanvas, library);
  preview.setVolume(world.localCube(3), 7);
  preview.start();
  preview.render = preview.render.bind(preview);

  function setMessage(text) { document.getElementById('game-message').textContent = text; }
  function playerText(p) { return `(${p.x}, ${p.y}, ${p.z})`; }
  function viewLayerText() { return `Z=${viewZ}${viewZ === world.player.z ? '（玩家层）' : '（观察层，非玩家高度）'}`; }
  function createStartingInventory() {
    const inv = new G.Inventory({ hotbarSize: 9, backpackSize: 27, stackSizeOf: (id) => tables.getItem(id)?.stackSize || 64 });
    inv.setSlot(0, 'stone', 16);
    inv.setSlot(1, 'machine_casing', 4);
    inv.setSlot(2, 'glass', 4);
    inv.setSlot(3, 'stone_bricks', 8);
    inv.setSlot(9, 'coal', 8);
    inv.setSlot(10, 'iron_ore', 4);
    inv.setSlot(11, 'oak_log', 4);
    inv.select(0);
    return inv;
  }
  const blockToItemId = new Map();
  for (const it of tables.listItems()) if (it.placeBlock) blockToItemId.set(it.placeBlock, it.id);

  // ---------- ASCII 主屏 ----------
  function cellFromEvent(ev) {
    const rect = asciiMap.getBoundingClientRect();
    return {
      x: Math.floor((ev.clientX - rect.left) / rect.width * world.width),
      y: Math.floor((ev.clientY - rect.top) / rect.height * world.depth)
    };
  }
  function drawMap() {
    const cw = MAP_W / world.width, ch = MAP_H / world.depth;
    actx.setTransform(1, 0, 0, 1, 0, 0);
    actx.fillStyle = '#061014'; actx.fillRect(0, 0, MAP_W, MAP_H);
    for (let y = 0; y < world.depth; y++) for (let x = 0; x < world.width; x++) {
      if ((x + y) % 2 === 0) { actx.fillStyle = 'rgba(78, 110, 108, .10)'; actx.fillRect(x * cw, y * ch, cw, ch); }
    }
    actx.strokeStyle = 'rgba(64, 103, 102, .25)'; actx.lineWidth = 1;
    for (let x = 0; x <= world.width; x++) { actx.beginPath(); actx.moveTo(x * cw + .5, 0); actx.lineTo(x * cw + .5, MAP_H); actx.stroke(); }
    for (let y = 0; y <= world.depth; y++) { actx.beginPath(); actx.moveTo(0, y * ch + .5); actx.lineTo(MAP_W, y * ch + .5); actx.stroke(); }
    actx.font = '700 14px "Cascadia Mono", "Consolas", "Liberation Mono", monospace';
    actx.textAlign = 'center'; actx.textBaseline = 'middle';
    for (let y = 0; y < world.depth; y++) for (let x = 0; x < world.width; x++) {
      const id = world.getBlock(x, y, viewZ);
      if (!id || id === 'air') continue;
      const def = library.get(id);
      actx.fillStyle = rgb(def.color);
      actx.fillText(def.glyph || '?', x * cw + cw / 2, y * ch + ch / 2 + 1);
    }
    // 悬停框
    if (hover) {
      actx.strokeStyle = 'rgba(241,197,106,.8)'; actx.lineWidth = 2;
      actx.strokeRect(hover.x * cw + 1, hover.y * ch + 1, cw - 2, ch - 2);
    }
    // 玩家 @ 只在玩家当前 Z 层显示
    if (viewZ === world.player.z) {
      const p = world.player;
      actx.fillStyle = '#f1c56a';
      actx.fillRect(p.x * cw + 1, p.y * ch + 1, cw - 2, ch - 2);
      actx.strokeStyle = '#fff3c4'; actx.lineWidth = 1; actx.strokeRect(p.x * cw + .5, p.y * ch + .5, cw - 1, ch - 1);
      actx.fillStyle = '#131609'; actx.font = '900 15px "Cascadia Mono", "Consolas", monospace';
      actx.fillText('@', p.x * cw + cw / 2, p.y * ch + ch / 2 + 1);
    }
  }
  function updateHoverInfo() {
    const el = document.getElementById('map-info');
    if (!hover) { el.textContent = `鼠标悬停查看坐标 · 当前显示${viewLayerText()}`; return; }
    const id = world.getBlock(hover.x, hover.y, viewZ);
    const name = id ? (library.get(id)?.name || id) : '越界';
    el.textContent = `ASCII 总览悬停 (${hover.x}, ${hover.y}, Z=${viewZ}) · ${name || id} · 只读（挖/放在立体视图中完成）`;
  }
  function toggleCell(x, y, z) {
    if (!world.inBounds(x, y, z)) { setMessage('越界：没有这个地块。'); return { ok: false, reason: 'out-of-bounds' }; }
    if (x === world.player.x && y === world.player.y && z === world.player.z) {
      setMessage('这里是玩家所在格，不能编辑。'); return { ok: false, reason: 'player-cell' };
    }
    const id = world.getBlock(x, y, z);
    let result;
    if (id === 'air') {
      if (inventory.count('stone') <= 0) { setMessage('石头库存为 0；先挖一块石头再放置。'); return { ok: false, reason: 'no-stone' }; }
      world.setBlock(x, y, z, 'stone'); inventory.remove('stone', 1);
      result = { ok: true, action: 'placed', x, y, z };
      setMessage(`放置 stone 到 (${x},${y},${z})，石头总数 ${inventory.count('stone')}。预览和多方块检测已刷新。`);
    } else if (id === 'stone') {
      world.setBlock(x, y, z, 'air'); inventory.add('stone', 1);
      result = { ok: true, action: 'mined', x, y, z };
      setMessage(`挖掉 (${x},${y},${z}) 的 stone，石头总数 ${inventory.count('stone')}。预览和多方块检测已刷新。`);
    } else {
      const name = library.get(id)?.name || id;
      setMessage(`(${x},${y},${z}) 是 ${name}；当前原型只支持挖放 stone。`);
      return { ok: false, reason: 'unsupported-block', id };
    }
    afterWorldChange();
    return result;
  }
  asciiMap.addEventListener('mousemove', (ev) => {
    const c = cellFromEvent(ev); hover = c; updateHoverInfo(); drawMap();
  });
  asciiMap.addEventListener('mouseleave', () => { hover = null; updateHoverInfo(); drawMap(); });

  // ---------- 地图/状态刷新 ----------
  function afterWorldChange() {
    found = tables.scanMultiblocks(world);
    drawMap();
    hoveredFaceId = null;
    preview.hoverId = null;
    preview.setVolume(world.localCube(3), 7);
    if (pointerLocked && altAim) refreshPreviewHoverAtPoint(aim.x, aim.y);
    else if (!pointerLocked && lastPreviewClient) refreshPreviewHover(lastPreviewClient.x, lastPreviewClient.y);
    else setPreviewTarget(null);
    updateStatus();
    updateHoverInfo();
    renderInventory();
  }
  function updateStatus() {
    document.getElementById('stat-player').textContent = `${playerText(world.player)} · ${verticalMode === 'grounded' ? '站立' : (verticalMode === 'apex' ? '跳跃顶点' : '下落中')}`;
    document.getElementById('stone-count').textContent = String(inventory.count('stone'));
    document.getElementById('stat-world').textContent = `${world.width}×${world.depth}×${world.height}`;
    document.getElementById('multiblock-found').textContent = found.length ? `${found.length}（${found.map((f) => f.name).join('、')}）` : '0';
    document.getElementById('map-z').textContent = String(viewZ);
  }
  function move(dx, dy) {
    if (dx !== 0 && dy !== 0) {
      const p = world.player;
      const sideX = world.getBlock(p.x + dx, p.y, p.z);
      const sideY = world.getBlock(p.x, p.y + dy, p.z);
      if (sideX !== 'air' || sideY !== 'air') {
        setMessage(`斜向被墙角挡住：侧格 (${p.x + dx},${p.y}) 是 ${library.get(sideX)?.name || sideX}，( ${p.x},${p.y + dy}) 是 ${library.get(sideY)?.name || sideY}。对角移动要求两侧格都是空气，不能穿墙角。`);
        return false;
      }
    }
    if (world.movePlayer(dx, dy)) {
      afterWorldChange();
      setMessage(`移动到 ${playerText(world.player)}。立体预览已重取以玩家为中心的 7×7×7 局部方块。`);
      return true;
    }
    const tx = world.player.x + dx, ty = world.player.y + dy;
    if (!world.inBounds(tx, ty, world.player.z)) return false;
    const id = world.getBlock(tx, ty, world.player.z);
    setMessage(`(${tx},${ty},${world.player.z}) 被 ${library.get(id)?.name || id} 挡住；在立体视图中左键点它挖掉，或换方向。`);
    return false;
  }
  function setViewZ(z) {
    viewZ = Math.max(0, Math.min(world.height - 1, z));
    updateStatus(); drawMap(); updateHoverInfo();
  }
  function resetEverything() {
    world = new G.StoneWorld(); inventory = createStartingInventory(); viewZ = world.player.z; hover = null;
    verticalMode = 'grounded'; apexUntil = 0; nextFallAt = 0; backpackOpen = true;
    heldMoveKeys.clear(); nextHeldMoveAt = 0;
    preview.reset(); preview.setAuto(false); syncPreviewReadout();
    afterWorldChange(); setMessage('地图与库存已重置：32×24×8 石地图，出生点周围 2 格凸柱清空。');
  }
  function stampKiln() {
    try {
      const res = tables.stampMultiblock(world, 'stone_kiln', { x: 13, y: 17, z: 4 }, 0);
      afterWorldChange();
      if (res.ok) setMessage(`测试石窑已成形：结构方块 ${res.counts.structure}、控制器 ${res.counts.controller}、物品输入 ${res.counts.item_input}、物品输出 ${res.counts.item_output}、能源输入 ${res.counts.energy_input}、空腔 ${res.counts.air || 0}。（不改库存，仅开发测试）`);
      else setMessage(`测试石窑放置后检测失败：${res.failures.slice(0, 3).map((x) => x.kind).join(', ')}`);
      return res;
    } catch (e) { setMessage('石窑放置失败：' + e.message); return { ok: false, error: e.message }; }
  }
  document.getElementById('reset-map').addEventListener('click', resetEverything);
  document.getElementById('build-kiln').addEventListener('click', stampKiln);
  document.getElementById('z-down').addEventListener('click', () => setViewZ(viewZ - 1));
  document.getElementById('z-up').addEventListener('click', () => setViewZ(viewZ + 1));

  // WASD 按住连续移动：节奏由 MOVE_INTERVAL_MS 控制，不再跟随系统按键重复率。
  const MOVE_INTERVAL_MS = 220; // 约 4.55 格/秒，便于观察与精确点击
  const heldMoveKeys = new Set();
  let nextHeldMoveAt = 0;
  function movementInputVector() {
    const b = preview.getMovementBasis();
    let dx = 0, dy = 0;
    if (heldMoveKeys.has('w')) { dx += b.forward[0]; dy += b.forward[1]; }
    if (heldMoveKeys.has('s')) { dx += b.back[0]; dy += b.back[1]; }
    if (heldMoveKeys.has('a')) { dx += b.left[0]; dy += b.left[1]; }
    if (heldMoveKeys.has('d')) { dx += b.right[0]; dy += b.right[1]; }
    if (dx === 0 && dy === 0) return null;
    return [Math.sign(dx), Math.sign(dy)];
  }
  function stepHeldMovement() {
    if (activeTab !== 'game' || heldMoveKeys.size === 0) return false;
    const v = movementInputVector();
    return v ? move(v[0], v[1]) : false;
  }
  setInterval(() => {
    if (activeTab !== 'game' || heldMoveKeys.size === 0) return;
    const now = performance.now();
    if (now < nextHeldMoveAt) return;
    stepHeldMovement();
    nextHeldMoveAt = now + MOVE_INTERVAL_MS;
  }, 20);
  window.addEventListener('blur', () => { heldMoveKeys.clear(); nextHeldMoveAt = 0; });
  window.addEventListener('keydown', (ev) => {
    if (ev.target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(ev.target.tagName)) return;
    if (activeTab !== 'game') return;
    const k = ev.key.toLowerCase();
    if (k === 'w' || k === 'a' || k === 's' || k === 'd') {
      ev.preventDefault();
      if (heldMoveKeys.has(k)) return; // 系统 key repeat 不再叠加移动
      const wasEmpty = heldMoveKeys.size === 0;
      heldMoveKeys.add(k);
      if (wasEmpty) { stepHeldMovement(); nextHeldMoveAt = performance.now() + MOVE_INTERVAL_MS; }
      return;
    }
    if (ev.code === 'Space' || k === ' ') { ev.preventDefault(); if (!ev.repeat) jump(); return; }
    if (k >= '1' && k <= '9' && k.length === 1) {
      inventory.select(Number(k) - 1); renderInventory();
      setMessage(`手持物品栏第 ${k} 格：${inventory.selectedSlot() ? (tables.getItem(inventory.selectedSlot().itemId)?.name || inventory.selectedSlot().itemId) : '空'}。`);
      return;
    }
    if (k === 'e') { ev.preventDefault(); toggleBackpack(); return; }
    if (k === '[') { setViewZ(viewZ - 1); ev.preventDefault(); }
    else if (k === ']') { setViewZ(viewZ + 1); ev.preventDefault(); }
  });
  window.addEventListener('keyup', (ev) => {
    const k = ev.key.toLowerCase();
    if (heldMoveKeys.delete(k) && heldMoveKeys.size === 0) nextHeldMoveAt = 0;
  });

  // ---------- 重力与跳跃：空格上升 1 格；失去支撑后按固定节拍下落 ----------
  const GRAVITY_TICK_MS = 30;
  const FALL_INTERVAL_MS = 120;
  const JUMP_HANG_MS = 140;
  function jump() {
    if (activeTab !== 'game') return false;
    if (verticalMode !== 'grounded') { setMessage(`${verticalMode === 'apex' ? '跳跃中' : '下落中'}不能再跳，等落地后再按空格。`); return false; }
    const p = world.player;
    if (!world.canJumpUp(p.x, p.y, p.z)) { setMessage('头顶被方块挡住，无法跳跃。'); return false; }
    p.z += 1;
    verticalMode = 'apex'; apexUntil = performance.now() + JUMP_HANG_MS; nextFallAt = 0;
    afterWorldChange();
    setMessage(`空格跳跃：上升到 Z=${p.z}（高度 1 格），到达顶点后受重力下落。`);
    return true;
  }
  function gravityTick() {
    if (activeTab !== 'game') return;
    const p = world.player, now = performance.now();
    if (verticalMode === 'grounded' && !world.hasSupport(p.x, p.y, p.z)) { verticalMode = 'falling'; nextFallAt = now; }
    if (verticalMode === 'apex' && now >= apexUntil) { verticalMode = 'falling'; nextFallAt = now; }
    if (verticalMode === 'falling') {
      if (world.hasSupport(p.x, p.y, p.z)) { verticalMode = 'grounded'; nextFallAt = 0; updateStatus(); setMessage(`落地于 ${playerText(p)}。`); return; }
      if (now >= nextFallAt) {
        if (p.z > 0) {
          p.z -= 1; nextFallAt = now + FALL_INTERVAL_MS;
          afterWorldChange();
          setMessage(`失去支撑：下落到 Z=${p.z}（重力每 ${FALL_INTERVAL_MS}ms 一格）。`);
        } else { verticalMode = 'grounded'; nextFallAt = 0; updateStatus(); }
      }
    }
  }
  setInterval(gravityTick, GRAVITY_TICK_MS);

  // ---------- 预览控制：指针锁定环视 + 按住 Alt 的编辑光标 ----------
  let pointerLocked = false;
  let altAim = false;
  let aim = { x: 360, y: 310 };
  let lastPreviewClient = null;
  let hoveredFaceId = null;
  const lookToggle = document.getElementById('look-toggle');
  const lookCrosshair = document.getElementById('look-crosshair');
  const aimCursor = document.getElementById('aim-cursor');
  function localToWorld(lx, ly, lz) { return { x: world.player.x - 3 + lx, y: world.player.y - 3 + ly, z: world.player.z - 3 + lz }; }
  function setPreviewTarget(hit) {
    const el = document.getElementById('preview-target');
    if (!el) return;
    if (!hit) { el.textContent = '移动鼠标瞄准一个方块面……（金色描边=当前光标目标）'; return; }
    const wp = localToWorld(hit.lx, hit.ly, hit.lz);
    const axis = hit.normal[0] ? 'x' : hit.normal[1] ? 'y' : 'z';
    const sign = (hit.normal[0] || hit.normal[1] || hit.normal[2]) > 0 ? '+' : '−';
    el.textContent = `目标：${library.get(hit.type)?.name || hit.type} · 局部(${hit.lx},${hit.ly},${hit.lz}) → 世界(${wp.x},${wp.y},${wp.z}) · 面 ${sign}${axis} · 左键挖 / 右键在外侧放`;
  }
  function updateLookUi() {
    if (lookToggle) {
      lookToggle.setAttribute('aria-pressed', String(pointerLocked));
      lookToggle.textContent = pointerLocked ? '退出鼠标环视（Esc）' : '进入鼠标环视（锁定鼠标）';
    }
    if (lookCrosshair) lookCrosshair.hidden = !(pointerLocked && !altAim);
    if (aimCursor) {
      aimCursor.hidden = !(pointerLocked && altAim);
      if (pointerLocked && altAim) {
        aimCursor.style.left = (aim.x / 720 * 100) + '%';
        aimCursor.style.top = (aim.y / 620 * 100) + '%';
      }
    }
  }
  function clearPreviewHover() {
    hoveredFaceId = null; preview.hoverId = null; preview.render(); setPreviewTarget(null);
  }
  function refreshPreviewHoverAtPoint(px, py) {
    const hit = preview.hitAtPoint(px, py);
    const id = hit ? hit.id : null;
    if (id !== hoveredFaceId) { hoveredFaceId = id; preview.hoverId = id; preview.render(); }
    setPreviewTarget(hit);
    return hit;
  }
  function refreshPreviewHover(clientX, clientY) {
    const rect = previewCanvas.getBoundingClientRect();
    const px = (clientX - rect.left) / rect.width * 720;
    const py = (clientY - rect.top) / rect.height * 620;
    return refreshPreviewHoverAtPoint(px, py);
  }
  function syncPreviewReadout() {
    const s = preview.getState();
    document.getElementById('preview-yaw').textContent = `yaw ${s.yawNormalized.toFixed(1)}° · 俯角 ${s.pitchDeg.toFixed(1)}°`;
    const auto = document.getElementById('preview-auto');
    auto.setAttribute('aria-pressed', String(s.autoRotate));
    auto.textContent = `自动旋转：${s.autoRotate ? '开' : '关'}`;
    const b = preview.getMovementBasis();
    const label = (d) => {
      let dir = (d[1] < 0 ? '北' : '') + (d[1] > 0 ? '南' : '') + (d[0] < 0 ? '西' : '') + (d[0] > 0 ? '东' : '');
      const sx = d[0] > 0 ? '+x' : d[0] < 0 ? '−x' : '';
      const sy = d[1] > 0 ? '+y' : d[1] < 0 ? '−y' : '';
      const delta = [sx, sy].filter(Boolean).join(' ') || '0';
      return `${dir || '原地'}（${delta}）`;
    };
    const el = document.getElementById('move-basis');
    if (el) el.textContent = `预览相对移动：W 屏幕上方 → ${label(b.forward)} · S → ${label(b.back)} · A 屏幕左 → ${label(b.left)} · D 屏幕右 → ${label(b.right)}`;
  }
  function afterPreviewViewButton() {
    syncPreviewReadout();
    if (pointerLocked && altAim) { aim = { x: 360, y: 310 }; updateLookUi(); refreshPreviewHoverAtPoint(aim.x, aim.y); }
    else if (!pointerLocked && lastPreviewClient) refreshPreviewHover(lastPreviewClient.x, lastPreviewClient.y);
  }
  function setAltAim(on) {
    if (!pointerLocked || on === altAim) return;
    altAim = on;
    if (on) {
      aim = { x: 360, y: 310 }; updateLookUi(); refreshPreviewHoverAtPoint(aim.x, aim.y);
      setMessage('编辑光标模式：移动鼠标选择方块面；左键挖 / 右键放；松开 Alt 回到环视。');
    } else {
      clearPreviewHover(); updateLookUi();
      setMessage('回到鼠标环视：滑动鼠标即可转动视角；按住 Alt 再显示编辑光标。');
    }
  }
  function actOnFace(hit, button) {
    if (!hit) { setMessage('光标下没有方块面；把光标移到可见的方块面上再点击。'); return; }
    const wp = localToWorld(hit.lx, hit.ly, hit.lz);
    if (button === 0) {
      const id = world.getBlock(wp.x, wp.y, wp.z);
      if (!id || id === 'air') { setMessage('这里已经是空气。'); return; }
      const itemId = blockToItemId.get(id);
      if (!itemId) { setMessage(`(${wp.x},${wp.y},${wp.z}) 的 ${library.get(id)?.name || id} 没有对应物品，暂时不能拾取。`); return; }
      const leftover = inventory.add(itemId, 1);
      if (leftover > 0) { setMessage(`物品栏与背包都满了，无法拾取 ${tables.getItem(itemId)?.name || itemId}。`); return; }
      world.setBlock(wp.x, wp.y, wp.z, 'air');
      afterWorldChange();
      setMessage(`立体视图左键：挖掉 (${wp.x},${wp.y},${wp.z}) 的 ${library.get(id)?.name || id}，获得 ${tables.getItem(itemId)?.name || itemId} ×1（总数 ${inventory.count(itemId)}）。`);
      return;
    }
    // 右键：在光标方块面的外侧（沿法线一格）放置当前手持物品对应的方块。
    const tlx = hit.lx + hit.normal[0], tly = hit.ly + hit.normal[1], tlz = hit.lz + hit.normal[2];
    if (tlx < 0 || tlx > 6 || tly < 0 || tly > 6 || tlz < 0 || tlz > 6) { setMessage('这个面的外侧超出了局部 7×7×7 窗口；换一个面或移动玩家。'); return; }
    const tw = localToWorld(tlx, tly, tlz);
    if (tw.x === world.player.x && tw.y === world.player.y && tw.z === world.player.z) { setMessage('不能把方块放在玩家所在格。'); return; }
    const slot = inventory.selectedSlot();
    const def = slot ? tables.getItem(slot.itemId) : null;
    const placeBlock = def?.placeBlock;
    if (!slot) { setMessage('当前物品栏槽是空的：先按 1–9 或在物品栏点一个槽选择手持物品。'); return; }
    if (!placeBlock) { setMessage(`当前手持 ${def?.name || slot.itemId} 不是可放置方块物品。`); return; }
    if (world.getBlock(tw.x, tw.y, tw.z) !== 'air') { setMessage('这个面的外侧不是空气，不能放置。'); return; }
    world.setBlock(tw.x, tw.y, tw.z, placeBlock); inventory.consumeSelected(1);
    afterWorldChange();
    const heldAfter = inventory.selectedSlot();
    setMessage(`立体视图右键：在 (${tw.x},${tw.y},${tw.z}) 放置 ${def.name}（${placeBlock}）；第 ${inventory.selected + 1} 格剩 ${heldAfter ? heldAfter.count : 0}。`);
  }

  // 未锁定鼠标：普通光标可直接悬停/点击方块面；鼠标移动不改视角，因此光标位置稳定。
  previewCanvas.addEventListener('pointerenter', (ev) => {
    if (pointerLocked) return;
    lastPreviewClient = { x: ev.clientX, y: ev.clientY };
    refreshPreviewHover(ev.clientX, ev.clientY);
  });
  previewCanvas.addEventListener('pointermove', (ev) => {
    if (pointerLocked) return;
    lastPreviewClient = { x: ev.clientX, y: ev.clientY };
    refreshPreviewHover(ev.clientX, ev.clientY);
  });
  previewCanvas.addEventListener('pointerleave', () => {
    if (pointerLocked) return;
    lastPreviewClient = null; clearPreviewHover();
  });
  previewCanvas.addEventListener('contextmenu', (ev) => ev.preventDefault());
  previewCanvas.addEventListener('mousedown', (ev) => {
    if (ev.button !== 0 && ev.button !== 2) return;
    ev.preventDefault();
    if (pointerLocked && !altAim) { setMessage('鼠标环视中：按住 Alt 显示编辑光标后再左键挖 / 右键放。'); return; }
    const hit = (pointerLocked && altAim) ? refreshPreviewHoverAtPoint(aim.x, aim.y) : refreshPreviewHover(ev.clientX, ev.clientY);
    actOnFace(hit, ev.button);
  });

  // 指针锁定：鼠标移动只产生相对位移，不再有屏幕边界；未按 Alt 时移动即环视。
  document.addEventListener('mousemove', (ev) => {
    if (!pointerLocked) return;
    if (altAim || ev.altKey) {
      if (!altAim) setAltAim(true);
      const rect = previewCanvas.getBoundingClientRect();
      const scale = 720 / rect.width;
      aim.x = Math.max(8, Math.min(712, aim.x + ev.movementX * scale));
      aim.y = Math.max(8, Math.min(612, aim.y + ev.movementY * scale));
      updateLookUi();
      refreshPreviewHoverAtPoint(aim.x, aim.y);
      return;
    }
    preview.setAuto(false);
    preview.look(ev.movementX, ev.movementY);
    syncPreviewReadout();
  });
  document.addEventListener('pointerlockchange', () => {
    const now = document.pointerLockElement === previewCanvas;
    if (now === pointerLocked) return;
    pointerLocked = now;
    altAim = false; aim = { x: 360, y: 310 }; lastPreviewClient = null;
    if (pointerLocked) {
      clearPreviewHover(); updateLookUi();
      setMessage('鼠标环视已开启：直接滑动即可环视（无边界）；按住 Alt 显示编辑光标，左键挖 / 右键放；Esc 退出。');
    } else {
      clearPreviewHover(); updateLookUi();
      setMessage('已退出鼠标环视：普通光标可直接悬停/点击方块面编辑；要自由环视请再点“进入鼠标环视”。');
    }
  });
  document.addEventListener('pointerlockerror', () => setMessage('浏览器拒绝了鼠标锁定；可继续用普通光标悬停/点击方块面，或用按钮旋转视角。'));
  if (lookToggle) lookToggle.addEventListener('click', () => {
    if (pointerLocked) { document.exitPointerLock(); return; }
    try {
      const ret = previewCanvas.requestPointerLock();
      if (ret && ret.catch) ret.catch(() => setMessage('浏览器拒绝了鼠标锁定；可继续用普通光标编辑方块面。'));
    } catch (err) { setMessage('鼠标锁定失败：' + err.message); }
  });
  window.addEventListener('keydown', (ev) => {
    if (ev.key === 'Alt' && pointerLocked) { ev.preventDefault(); if (!altAim) setAltAim(true); }
  });
  window.addEventListener('keyup', (ev) => {
    if (ev.key === 'Alt' && altAim) { ev.preventDefault(); setAltAim(false); }
  });

  document.getElementById('preview-left').addEventListener('click', () => { preview.setAuto(false); preview.stepYaw(-45); afterPreviewViewButton(); });
  document.getElementById('preview-right').addEventListener('click', () => { preview.setAuto(false); preview.stepYaw(45); afterPreviewViewButton(); });
  document.getElementById('pitch-down').addEventListener('click', () => { preview.setAuto(false); preview.stepPitch(-10); afterPreviewViewButton(); });
  document.getElementById('pitch-up').addEventListener('click', () => { preview.setAuto(false); preview.stepPitch(10); afterPreviewViewButton(); });
  document.getElementById('preview-reset').addEventListener('click', () => {
    preview.reset(); hoveredFaceId = null; syncPreviewReadout();
    if (pointerLocked && altAim) { aim = { x: 360, y: 310 }; updateLookUi(); refreshPreviewHoverAtPoint(aim.x, aim.y); }
    else if (!pointerLocked && lastPreviewClient) refreshPreviewHover(lastPreviewClient.x, lastPreviewClient.y);
  });
  document.getElementById('preview-auto').addEventListener('click', () => { preview.setAuto(!preview.autoRotate); syncPreviewReadout(); });
  setInterval(syncPreviewReadout, 250);
  updateLookUi();
  syncPreviewReadout();

  // ---------- 物品栏（9 格）与背包（27 格） ----------
  function slotHtml(slot, index, isHotbar) {
    const def = slot ? tables.getItem(slot.itemId) : null;
    const name = def ? def.name : (slot ? slot.itemId : '空');
    const title = slot
      ? `${index + 1} · ${name} ×${slot.count}${def?.placeBlock ? ' · 放置 ' + def.placeBlock : ''}${isHotbar ? '（点击选择；Shift+点击移到背包）' : '（点击移到物品栏）'}`
      : `空槽 ${index + 1}`;
    const glyph = slot
      ? `<span class="glyph" style="color:${rgb(def?.color || [200, 200, 200])}">${esc(def?.glyph || '?')}</span>`
      : '<span class="empty-mark">·</span>';
    return `<button type="button" class="inv-slot ${slot ? '' : 'empty'}${isHotbar && index === inventory.selected ? ' selected' : ''}" data-slot="${index}" title="${esc(title)}">${isHotbar ? `<span class="slot-no">${index + 1}</span>` : ''}${glyph}${slot ? `<span class="count">${slot.count}</span>` : ''}</button>`;
  }
  function renderInventory() {
    const hotbarEl = document.getElementById('hotbar');
    const backpackEl = document.getElementById('backpack');
    if (!hotbarEl || !backpackEl) return;
    hotbarEl.innerHTML = inventory.hotbar().map((s, i) => slotHtml(s, i, true)).join('');
    backpackEl.innerHTML = inventory.backpack().map((s, j) => slotHtml(s, j + inventory.hotbarSize, false)).join('');
    backpackEl.hidden = !backpackOpen;
    const btn = document.getElementById('toggle-backpack');
    if (btn) { btn.setAttribute('aria-pressed', String(backpackOpen)); btn.textContent = backpackOpen ? '收起背包' : '打开背包（E）'; }
    const sel = inventory.selectedSlot();
    const def = sel ? tables.getItem(sel.itemId) : null;
    const hand = document.getElementById('hand-readout');
    if (hand) hand.textContent = sel ? `手持 [${inventory.selected + 1}] ${def?.name || sel.itemId} ×${sel.count}${def?.placeBlock ? ' → ' + def.placeBlock : ' · 不可放置'}` : `手持 [${inventory.selected + 1}] 空`;
  }
  function toggleBackpack() {
    backpackOpen = !backpackOpen;
    renderInventory();
    setMessage(`${backpackOpen ? '打开背包' : '收起背包'}（背包 ${inventory.backpack().filter(Boolean).length} 个有物品的槽）。`);
  }
  function handleInventoryClick(ev) {
    const btn = ev.target.closest ? ev.target.closest('.inv-slot') : null;
    if (!btn) return;
    const index = Number(btn.dataset.slot);
    const isHotbar = index < inventory.hotbarSize;
    const slot = inventory.getSlot(index);
    if (isHotbar) {
      if (ev.shiftKey) {
        if (!slot) return;
        const dest = inventory.findDestination(slot.itemId, inventory.hotbarSize, inventory.totalSize);
        if (dest < 0) { setMessage('背包没有空位，无法移动。'); return; }
        inventory.moveStack(index, dest);
        setMessage(`将物品栏第 ${index + 1} 格移到背包第 ${dest - inventory.hotbarSize + 1} 格。`);
        renderInventory(); return;
      }
      inventory.select(index);
      const s = inventory.selectedSlot();
      setMessage(`手持：${s ? (tables.getItem(s.itemId)?.name || s.itemId) + ' ×' + s.count : '空'}（物品栏第 ${index + 1} 格）。`);
      renderInventory(); return;
    }
    if (!slot) return;
    const dest = inventory.findDestination(slot.itemId, 0, inventory.hotbarSize);
    if (dest < 0) { setMessage('物品栏没有空位或可堆叠槽，无法放回物品栏。'); return; }
    inventory.moveStack(index, dest);
    inventory.select(dest);
    const s = inventory.selectedSlot();
    setMessage(`背包物品移到物品栏第 ${dest + 1} 格并选中：${s ? (tables.getItem(s.itemId)?.name || s.itemId) + ' ×' + s.count : '空'}。`);
    renderInventory();
  }
  document.getElementById('hotbar').addEventListener('click', handleInventoryClick);
  document.getElementById('backpack').addEventListener('click', handleInventoryClick);
  document.getElementById('toggle-backpack').addEventListener('click', toggleBackpack);

  // ---------- 页签与内容表 ----------
  function setTab(tab) {
    heldMoveKeys.clear();
    nextHeldMoveAt = 0;
    activeTab = tab;
    for (const b of document.querySelectorAll('.tabs button')) b.classList.toggle('active', b.dataset.tab === tab);
    for (const p of document.querySelectorAll('.tab-panel')) p.hidden = p.id !== 'tab-' + tab;
    if (tab === 'tables') renderTables();
  }
  for (const b of document.querySelectorAll('.tabs button')) b.addEventListener('click', () => setTab(b.dataset.tab));

  function renderSummary() {
    const s = tables.summary();
    document.getElementById('summary-grid').innerHTML = [
      ['方块库块数', s.blocks], ['物品表', s.items], ['配方表', s.recipes], ['多方块结构表', s.multiblocks]
    ].map(([k, v]) => `<div class="summary-card"><span>${esc(k)}</span><strong>${v}</strong></div>`).join('');
    document.getElementById('block-count').textContent = `${s.blocks} blocks`;
    document.getElementById('items-count').textContent = `${s.items} items`;
    document.getElementById('recipes-count').textContent = `${s.recipes} recipes`;
    document.getElementById('multiblocks-count').textContent = `${s.multiblocks} multiblocks`;
  }
  function renderBlockDetail(block) {
    selectedBlock = block;
    if (!block) { document.getElementById('block-detail').innerHTML = '<p class="muted">没有方块。</p>'; return; }
    document.getElementById('block-detail').innerHTML = `<h3>${esc(block.name)} <small><code>${esc(block.id)}</code></small></h3>
      <p>${esc(block.description || '')}</p>
      <div class="tags">${block.tags.map((t) => `<span class="tag">${esc(t)}</span>`).join('')}</div>
      <div class="mb-facts"><b>类别</b> ${esc(block.category)} · <b>实体</b> ${block.solid ? '是' : '否'} · <b>字形</b> <code>${esc(block.glyph || ' ')}</code> · <b>颜色</b> <span style="color:${rgb(block.color)}">■</span> ${block.color.join(',')}</div>`;
  }
  function renderBlockSearch() {
    const q = document.getElementById('block-search').value;
    const results = tables.searchBlocks(q, { excludeAir: q.trim() === '', limit: 32 });
    const wrap = document.getElementById('block-search-results');
    wrap.innerHTML = '';
    for (const block of results) {
      const btn = document.createElement('button');
      btn.type = 'button'; btn.className = 'search-result';
      btn.innerHTML = `<b>${esc(block.id)}</b><span>${esc(block.name)}</span><small>${esc(block.category)} · ${esc(block.tags.join(', '))}</small>`;
      btn.addEventListener('click', () => renderBlockDetail(block));
      wrap.appendChild(btn);
    }
    if (!results.length) wrap.innerHTML = '<p class="muted">没有匹配的方块。</p>';
    if (selectedBlock) {
      const fresh = library.get(selectedBlock.id);
      if (fresh) renderBlockDetail(fresh);
    }
  }
  document.getElementById('block-search').addEventListener('input', renderBlockSearch);

  function renderItems() {
    const rows = tables.listItems().map((it) => `<tr><td><code>${esc(it.id)}</code></td><td>${esc(it.name)}</td><td>${esc(it.category)}</td><td>${it.stackSize}</td><td>${it.placeBlock ? `<code>${esc(it.placeBlock)}</code>` : '<span class="muted">—</span>'}</td><td>${esc(it.description || '')}</td></tr>`).join('');
    document.getElementById('items-table').innerHTML = '<thead><tr><th>物品 ID</th><th>名称</th><th>类别</th><th>堆叠</th><th>可放置方块</th><th>说明</th></tr></thead><tbody>' + rows + '</tbody>';
  }
  function itemName(id) { return `${tables.getItem(id)?.name || id} <code>${id}</code>`; }
  function recipeList(rows) { return rows.map((r) => `${esc(tables.getItem(r.item)?.name || r.item)} <code>${esc(r.item)}</code> ×${r.count}`).join('<br>'); }
  function stationName(station) {
    if (station === 'hand') return '手工';
    if (station === 'crafting_table') return '工作台';
    return `${tables.getMultiblock(station)?.name || station} <code>${esc(station)}</code>`;
  }
  function renderRecipes() {
    const rows = tables.listRecipes().map((r) => `<tr><td>${esc(r.name)}<br><code>${esc(r.id)}</code></td><td>${stationName(r.station)}</td><td>${recipeList(r.inputs)}</td><td>${recipeList(r.outputs)}</td><td>${r.durationTicks} tick</td><td>${r.energyPerTick}/t</td></tr>`).join('');
    document.getElementById('recipes-table').innerHTML = '<thead><tr><th>配方</th><th>工作站</th><th>输入</th><th>输出</th><th>时长</th><th>能源</th></tr></thead><tbody>' + rows + '</tbody>';
  }
  function renderMultiblocks() {
    const wrap = document.getElementById('multiblock-list');
    wrap.innerHTML = '';
    for (const def of tables.listMultiblocks()) {
      const layers = def.pattern.layers.slice().reverse();
      const pattern = layers.map((layer, i) => `z=${def.dimensions.height - 1 - i}\n` + layer.join('\n')).join('\n\n');
      const roleCounts = Object.entries(def.roleCellCounts).map(([role, n]) => `<span class="role-chip">${esc(ROLE[role] || role)} ×${n}</span>`).join(' ');
      const minimums = Object.entries(def.minimums).map(([role, n]) => `${esc(ROLE[role] || role)} ≥${n}`).join(' · ') || '无';
      const blockMins = Object.entries(def.minBlockCounts).map(([id, n]) => `<code>${esc(id)}</code> ≥${n}`).join(' · ') || '无';
      const legend = Object.entries(def.parts).map(([ch, p]) => `<div><b>${esc(ch)}</b> ${esc(p.label)}（${esc(ROLE[p.role] || p.role)}）：${esc((p.accept.blocks || []).join(', ') || p.accept.tags.map((t) => '#' + t).join(', ') || (p.accept.anySolid ? 'any solid' : ''))}</div>`).join('');
      const el = document.createElement('article');
      el.className = 'multiblock-card';
      el.innerHTML = `<h3>${esc(def.name)} <small><code>${esc(def.id)}</code></small></h3>
        <div class="mb-layout">
          <pre class="pattern">${esc(pattern)}</pre>
          <div class="mb-facts">
            <div><b>尺寸</b> ${def.dimensions.width}×${def.dimensions.depth}×${def.dimensions.height}（W×D×H）</div>
            <div><b>控制器</b> 字符 <code>${esc(def.controllerChar)}</code> · 局部 (${def.controller.x},${def.controller.y},${def.controller.z})</div>
            <div><b>控制器方块</b> ${def.controllerBlockIds.map((id) => `<code>${esc(id)}</code>`).join(', ')}</div>
            <div><b>旋转</b> ${def.facings.length} 个 90° 朝向（0/1/2/3）</div>
            <div style="margin-top:6px">${roleCounts}</div>
            <div style="margin-top:6px"><b>最少结构方块</b> ${def.minimums.structure ?? 0}（只统计 structure 角色，舱口/控制器不计入）</div>
            <div><b>minimums</b> ${minimums}</div>
            <div><b>minBlockCounts</b> ${blockMins}</div>
          </div>
          <div class="mb-legend"><div><b>模式字符</b></div>${legend}</div>
        </div>
        <div class="mb-note">${esc(def.notes || '')}<br>pattern：z 从上到下；每层行从北到南，行内从西到东。</div>`;
      wrap.appendChild(el);
    }
  }
  function renderTables() { renderSummary(); renderBlockSearch(); renderItems(); renderRecipes(); renderMultiblocks(); }

  // ---------- 供浏览器验收/开发者使用的只读状态 ----------
  window.GMNH_SLICE = {
    tables, library, preview,
    get world() { return world; },
    get inventory() { return inventory; },
    getState: () => ({
      player: { ...world.player }, viewZ, inventory: { stone: inventory.count('stone') },
      hotbar: inventory.hotbar(), backpack: inventory.backpack(), selectedHotbar: inventory.selected,
      backpackOpen, verticalMode, grounded: verticalMode === 'grounded', activeTab,
      pointerLocked, altAim, hoveredFaceId: preview.hoverId, aim: { ...aim },
      found: found.map((f) => ({ definitionId: f.definitionId, name: f.name, facing: f.facing, controllerPos: { ...f.controllerPos }, counts: f.counts })),
      world: { width: world.width, depth: world.depth, height: world.height, stone: world.countBlock('stone'), air: world.countBlock('air') },
      preview: preview.getState()
    }),
    move, jump, setViewZ, toggleCell: (x, y, z) => toggleCell(x, y, z === undefined ? viewZ : z), reset: resetEverything, stampKiln, setTab, renderTables,
    searchBlocks: (q, opts) => tables.searchBlocks(q, opts)
  };

  // 初始渲染
  renderSummary();
  afterWorldChange();
  setTab('game');
  setMessage('初始化完成：按住 WASD 连续移动（220ms/格，禁止对角穿墙角）；空格跳跃 1 格，脚下无支撑会下落。1–9 选择物品栏、E 开关背包；左键挖方块拾取、右键放当前手持物品的可放置方块。点“进入鼠标环视”可锁定鼠标自由环视（Esc 退出；环视中按住 Alt 编辑）。');
})(typeof globalThis !== 'undefined' ? globalThis : this);

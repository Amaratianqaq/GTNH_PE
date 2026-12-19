// Optional browser acceptance for GMNH gameplay slice v2:
// pointer-lock look (no cursor boundary), Alt edit cursor / 3D mining+placing, read-only ASCII minimap.
// Usage: NODE_PATH=<path-to-node_modules-containing-playwright> node tests/browser-verify.cjs
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const { pathToFileURL } = require('url');

const rootDir = path.join(__dirname, '..');
const out = path.join(rootDir, 'screenshots');
fs.mkdirSync(out, { recursive: true });
const DEFAULT_PITCH = 35.264389682754654;

async function main() {
  let browser;
  try { browser = await chromium.launch({ channel: 'chrome', headless: true }); }
  catch (e) { browser = await chromium.launch({ channel: 'msedge', headless: true }); }
  const page = await browser.newPage({ viewport: { width: 1440, height: 1100 } });
  const errors = [];
  page.on('pageerror', (e) => errors.push(String(e)));
  page.on('console', (m) => { if (m.type() === 'error') errors.push('console: ' + m.text()); });
  await page.goto(pathToFileURL(path.join(rootDir, 'index.html')).href);
  await page.waitForFunction(() => window.GMNH_SLICE && window.GMNH_SLICE.preview && window.GMNH_SLICE.tables);
  await page.waitForTimeout(250);
  await page.evaluate(() => window.GMNH_SLICE.preview.setAuto(false));
  await page.screenshot({ path: path.join(out, 'game-initial.png'), fullPage: true });
  const initial = await page.evaluate(() => window.GMNH_SLICE.getState());
  const summary = await page.evaluate(() => window.GMNH_SLICE.tables.summary());

  // --- WASD relative to preview, default yaw=-45° ---
  const basisInitial = await page.evaluate(() => window.GMNH_SLICE.preview.getMovementBasis());
  await page.keyboard.press('d'); await page.waitForTimeout(50);
  const afterMove = await page.evaluate(() => window.GMNH_SLICE.getState().player);
  await page.keyboard.press('a'); await page.waitForTimeout(50);
  const afterReturn = await page.evaluate(() => window.GMNH_SLICE.getState().player);
  await page.evaluate(() => window.GMNH_SLICE.preview.setYaw(90)); await page.waitForTimeout(50);
  const basis90 = await page.evaluate(() => window.GMNH_SLICE.preview.getMovementBasis());
  await page.keyboard.press('d'); await page.waitForTimeout(50);
  const playerAfterYaw90D = await page.evaluate(() => window.GMNH_SLICE.getState().player);
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(60);

  // --- Held WASD continuous movement: fixed 220ms cadence, not OS key-repeat rate ---
  await page.keyboard.down('w'); await page.waitForTimeout(300);
  const holdAfter300ms = await page.evaluate(() => window.GMNH_SLICE.getState().player);
  await page.waitForTimeout(350);
  const holdAfter650ms = await page.evaluate(() => window.GMNH_SLICE.getState().player);
  await page.keyboard.up('w'); await page.waitForTimeout(300);
  const holdAfterRelease = await page.evaluate(() => window.GMNH_SLICE.getState().player);
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(60);

  // --- Diagonal move cannot cut between two orthogonally adjacent stones ---
  const cornerSetup = await page.evaluate(() => {
    const w = window.GMNH_SLICE.world, p = w.player;
    w.setBlock(p.x + 1, p.y, p.z, 'stone');
    w.setBlock(p.x, p.y - 1, p.z, 'stone');
    w.setBlock(p.x + 1, p.y - 1, p.z, 'air');
    return { player: { ...p }, east: w.getBlock(p.x + 1, p.y, p.z), north: w.getBlock(p.x, p.y - 1, p.z), diagonal: w.getBlock(p.x + 1, p.y - 1, p.z) };
  });
  await page.keyboard.press('s'); // default yaw -45: back/NE = (+1,-1)
  await page.waitForTimeout(40);
  const cornerBlocked = await page.evaluate(() => ({
    player: window.GMNH_SLICE.getState().player,
    message: document.getElementById('game-message').textContent
  }));
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(60);

  // --- ASCII minimap click is read-only ---
  const mapBefore = await page.evaluate(() => window.GMNH_SLICE.getState().world.stone);
  const mapBox = await page.locator('#ascii-map').boundingBox();
  await page.mouse.click(mapBox.x + mapBox.width * .45, mapBox.y + mapBox.height * .45);
  await page.waitForTimeout(40);
  const mapAfter = await page.evaluate(() => window.GMNH_SLICE.getState().world.stone);
  const mapEditReadOnly = mapBefore === mapAfter;

  // --- Pointer lock: no cursor drift, mouse move rotates without holding any button ---
  await page.locator('#look-toggle').scrollIntoViewIfNeeded();
  const toggleBox = await page.locator('#look-toggle').boundingBox();
  const mouse = { x: toggleBox.x + toggleBox.width / 2, y: toggleBox.y + toggleBox.height / 2 };
  await page.mouse.click(mouse.x, mouse.y);
  await page.waitForTimeout(200);
  const lockedAfterClick = await page.evaluate(() => ({ locked: document.pointerLockElement === document.getElementById('preview'), state: window.GMNH_SLICE.getState().pointerLocked }));
  const lookStart = await page.evaluate(() => window.GMNH_SLICE.preview.getState());
  // Move 60 CSS px right while pointer is locked.
  mouse.x += 60; await page.mouse.move(mouse.x, mouse.y); await page.waitForTimeout(60);
  const afterRight = await page.evaluate(() => window.GMNH_SLICE.preview.getState());
  // Move 25 CSS px up while pointer is locked.
  mouse.y -= 25; await page.mouse.move(mouse.x, mouse.y); await page.waitForTimeout(60);
  const afterUp = await page.evaluate(() => window.GMNH_SLICE.preview.getState());
  const lockedAfterMoves = await page.evaluate(() => document.pointerLockElement === document.getElementById('preview'));
  await page.screenshot({ path: path.join(out, 'game-after-look.png'), fullPage: true });

  // Normalize view while still locked, then Alt = virtual edit cursor at center.
  await page.evaluate(() => window.GMNH_SLICE.preview.setView(-45, 35.264389682754654));
  await page.keyboard.down('Alt'); await page.waitForTimeout(80);
  const altActive = await page.evaluate(() => ({ altAim: window.GMNH_SLICE.getState().altAim, aim: window.GMNH_SLICE.getState().aim, hoverId: window.GMNH_SLICE.preview.hoverId }));
  const centerFace = await page.evaluate(() => {
    const S = window.GMNH_SLICE, p = S.preview;
    const f = p.lastFaces.find((x) => x.id === p.hoverId);
    if (!f) return null;
    return { id: f.id, type: f.type, lx: f.lx, ly: f.ly, lz: f.lz, normal: f.normal.slice() };
  });
  const centerWorld = { x: initial.player.x - 3 + centerFace.lx, y: initial.player.y - 3 + centerFace.ly, z: initial.player.z - 3 + centerFace.lz };
  const centerTarget = { x: centerWorld.x + centerFace.normal[0], y: centerWorld.y + centerFace.normal[1], z: centerWorld.z + centerFace.normal[2] };

  // Right click in Alt mode: place stone on outward neighbour of center face.
  await page.mouse.down({ button: 'right' }); await page.mouse.up({ button: 'right' }); await page.waitForTimeout(100);
  const afterAltPlace = await page.evaluate((t) => {
    const s = window.GMNH_SLICE.getState();
    return { targetBlock: window.GMNH_SLICE.world.getBlock(t.x, t.y, t.z), inventory: s.inventory.stone, faces: s.preview.faceCount, hoverId: window.GMNH_SLICE.preview.hoverId, altAim: s.altAim };
  }, centerTarget);

  // Left click in Alt mode: mine the currently hovered stone face.
  const beforeAltMine = await page.evaluate(() => {
    const S = window.GMNH_SLICE, p = S.preview; const f = p.lastFaces.find((x) => x.id === p.hoverId);
    if (!f) return null;
    return { type: f.type, lx: f.lx, ly: f.ly, lz: f.lz, normal: f.normal.slice(), hoverId: f.id };
  });
  const mineWorld = beforeAltMine ? { x: initial.player.x - 3 + beforeAltMine.lx, y: initial.player.y - 3 + beforeAltMine.ly, z: initial.player.z - 3 + beforeAltMine.lz } : null;
  await page.mouse.down({ button: 'left' }); await page.mouse.up({ button: 'left' }); await page.waitForTimeout(100);
  const afterAltMine = await page.evaluate((w) => {
    const s = window.GMNH_SLICE.getState();
    return { block: w ? window.GMNH_SLICE.world.getBlock(w.x, w.y, w.z) : null, inventory: s.inventory.stone, faces: s.preview.faceCount };
  }, mineWorld);
  await page.keyboard.up('Alt'); await page.waitForTimeout(80);
  const altReleased = await page.evaluate(() => ({ altAim: window.GMNH_SLICE.getState().altAim, locked: window.GMNH_SLICE.getState().pointerLocked }));
  await page.evaluate(() => document.exitPointerLock()); await page.waitForTimeout(120);
  const unlockedAfterEsc = await page.evaluate(() => ({ locked: window.GMNH_SLICE.getState().pointerLocked, pointerElementNull: document.pointerLockElement === null }));

  // --- Unlocked normal cursor can hover and edit without rotating camera ---
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(80);
  const candidate = await page.evaluate(() => {
    const S = window.GMNH_SLICE, p = S.preview, w = S.world;
    const canvas = document.getElementById('preview'), rect = canvas.getBoundingClientRect();
    for (let i = p.lastFaces.length - 1; i >= 0; i--) {
      const f = p.lastFaces[i]; if (f.type !== 'stone') continue;
      const cx = f.poly.reduce((s, q) => s + q[0], 0) / f.poly.length;
      const cy = f.poly.reduce((s, q) => s + q[1], 0) / f.poly.length;
      const clientX = rect.left + cx / 720 * rect.width, clientY = rect.top + cy / 620 * rect.height;
      if (document.elementFromPoint(clientX, clientY) !== canvas) continue;
      const hit = p.hitAtPoint(cx, cy); if (!hit || hit.id !== f.id) continue;
      return { id: f.id, clientX, clientY, world: { x: w.player.x - 3 + f.lx, y: w.player.y - 3 + f.ly, z: w.player.z - 3 + f.lz } };
    }
    return null;
  });
  await page.mouse.move(5, 5); await page.mouse.move(candidate.clientX, candidate.clientY); await page.waitForTimeout(80);
  const unlockedHover = await page.evaluate(() => ({ hoverId: window.GMNH_SLICE.preview.hoverId, target: document.getElementById('preview-target').textContent }));
  const yawBeforeUnlockedClick = await page.evaluate(() => window.GMNH_SLICE.preview.getState().yaw);
  await page.mouse.click(candidate.clientX, candidate.clientY, { button: 'left' }); await page.waitForTimeout(80);
  const unlockedEdit = await page.evaluate((c) => { const s = window.GMNH_SLICE.getState(); return { block: window.GMNH_SLICE.world.getBlock(c.world.x, c.world.y, c.world.z), inventory: s.inventory.stone, hoverId: window.GMNH_SLICE.preview.hoverId }; }, candidate);
  const yawAfterUnlockedClick = await page.evaluate(() => window.GMNH_SLICE.preview.getState().yaw);
  await page.mouse.move(5, 5);

  // --- Gravity: Space jump rises exactly one cell (apex) then falls back and lands ---
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(70);
  await page.keyboard.press('Space'); await page.waitForTimeout(50);
  const jumpApex = await page.evaluate(() => ({ player: window.GMNH_SLICE.getState().player, verticalMode: window.GMNH_SLICE.getState().verticalMode, grounded: window.GMNH_SLICE.getState().grounded }));
  await page.waitForTimeout(340);
  const jumpLanded = await page.evaluate(() => ({ player: window.GMNH_SLICE.getState().player, verticalMode: window.GMNH_SLICE.getState().verticalMode, grounded: window.GMNH_SLICE.getState().grounded }));

  // --- Gravity: removing the support column makes the player fall and land on the next solid block ---
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(70);
  const fallSetup = await page.evaluate(() => {
    const w = window.GMNH_SLICE.world, p = w.player;
    for (let z = 1; z <= 3; z++) w.setBlock(p.x, p.y, z, 'air');
    return { x: p.x, y: p.y, z: p.z, landZ: 1 };
  });
  await page.waitForTimeout(85);
  const fallMid = await page.evaluate(() => ({ player: window.GMNH_SLICE.getState().player, verticalMode: window.GMNH_SLICE.getState().verticalMode }));
  await page.waitForTimeout(440);
  const fallLanded = await page.evaluate(() => ({ player: window.GMNH_SLICE.getState().player, verticalMode: window.GMNH_SLICE.getState().verticalMode, grounded: window.GMNH_SLICE.getState().grounded }));
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(70);

  // --- Inventory / hotbar: select glass, place it, shift-move to backpack, click back to hotbar ---
  const inventoryInitial = await page.evaluate(() => {
    const s = window.GMNH_SLICE.getState();
    return { hotbar: s.hotbar, backpack: s.backpack, selectedHotbar: s.selectedHotbar, hotbarSlots: document.querySelectorAll('#hotbar .inv-slot').length, backpackSlots: document.querySelectorAll('#backpack .inv-slot').length, hand: document.getElementById('hand-readout').textContent };
  });
  await page.locator('#hotbar .inv-slot[data-slot="2"]').click(); await page.waitForTimeout(70);
  const hotbarSelected = await page.evaluate(() => ({ selectedHotbar: window.GMNH_SLICE.getState().selectedHotbar, hand: document.getElementById('hand-readout').textContent }));
  await page.locator('#preview').scrollIntoViewIfNeeded(); await page.waitForTimeout(80);
  const glassCandidate = await page.evaluate(() => {
    const S = window.GMNH_SLICE, p = S.preview, w = S.world, canvas = document.getElementById('preview'), rect = canvas.getBoundingClientRect();
    for (let i = p.lastFaces.length - 1; i >= 0; i--) {
      const f = p.lastFaces[i]; if (!f.type || f.type === 'air') continue;
      const tx = f.lx + f.normal[0], ty = f.ly + f.normal[1], tz = f.lz + f.normal[2];
      if (tx < 0 || tx > 6 || ty < 0 || ty > 6 || tz < 0 || tz > 6) continue;
      const wx = w.player.x - 3 + tx, wy = w.player.y - 3 + ty, wz = w.player.z - 3 + tz;
      if (wx === w.player.x && wy === w.player.y && wz === w.player.z) continue;
      if (w.getBlock(wx, wy, wz) !== 'air') continue;
      const cx = f.poly.reduce((s, q) => s + q[0], 0) / f.poly.length, cy = f.poly.reduce((s, q) => s + q[1], 0) / f.poly.length;
      const clientX = rect.left + cx / 720 * rect.width, clientY = rect.top + cy / 620 * rect.height;
      if (document.elementFromPoint(clientX, clientY) !== canvas) continue;
      const hit = p.hitAtPoint(cx, cy); if (!hit || hit.id !== f.id) continue;
      return { id: f.id, type: f.type, clientX, clientY, targetWorld: { x: wx, y: wy, z: wz } };
    }
    return null;
  });
  await page.mouse.move(5, 5); await page.mouse.move(glassCandidate.clientX, glassCandidate.clientY); await page.waitForTimeout(80);
  await page.mouse.click(glassCandidate.clientX, glassCandidate.clientY, { button: 'right' }); await page.waitForTimeout(110);
  const afterGlassPlace = await page.evaluate((c) => {
    const s = window.GMNH_SLICE.getState();
    return { block: window.GMNH_SLICE.world.getBlock(c.targetWorld.x, c.targetWorld.y, c.targetWorld.z), hotbar2: s.hotbar[2], hotbar: s.hotbar, faces: s.preview.faceCount };
  }, glassCandidate);
  await page.locator('#hotbar .inv-slot[data-slot="2"]').click({ modifiers: ['Shift'] }); await page.waitForTimeout(90);
  const afterShiftMove = await page.evaluate(() => {
    const s = window.GMNH_SLICE.getState();
    return { hotbar2: s.hotbar[2], backpackGlass: s.backpack.map((x, i) => x && x.itemId === 'glass' ? { slot: i + 9, count: x.count } : null).filter(Boolean), selectedHotbar: s.selectedHotbar, hand: document.getElementById('hand-readout').textContent };
  });
  await page.locator('#backpack .inv-slot[data-slot="12"]').click(); await page.waitForTimeout(90);
  const afterBackpackClick = await page.evaluate(() => {
    const s = window.GMNH_SLICE.getState();
    return { hotbar2: s.hotbar[2], backpack12: s.backpack[12], selectedHotbar: s.selectedHotbar, hand: document.getElementById('hand-readout').textContent };
  });
  await page.screenshot({ path: path.join(out, 'game-inventory.png'), fullPage: true });
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(70);

  // --- Kiln stamp, content tables, reset, layout ---
  await page.evaluate(() => window.GMNH_SLICE.reset()); await page.waitForTimeout(60);
  await page.locator('#build-kiln').click(); await page.waitForTimeout(120);
  const afterKiln = await page.evaluate(() => window.GMNH_SLICE.getState());
  const kilnMsg = await page.locator('#game-message').textContent();
  await page.screenshot({ path: path.join(out, 'game-after-kiln.png'), fullPage: true });
  await page.locator('.tabs button[data-tab="tables"]').click(); await page.waitForTimeout(80);
  await page.locator('#block-search').fill('石头'); await page.waitForTimeout(80);
  await page.locator('#block-search-results .search-result').first().click(); await page.waitForTimeout(60);
  const tablesState = await page.evaluate(() => ({
    summary: window.GMNH_SLICE.tables.summary(),
    itemRows: document.querySelectorAll('#items-table tbody tr').length,
    recipeRows: document.querySelectorAll('#recipes-table tbody tr').length,
    multiblockCards: document.querySelectorAll('#multiblock-list .multiblock-card').length,
    searchResults: [...document.querySelectorAll('#block-search-results .search-result b')].map((x) => x.textContent),
    detail: document.querySelector('#block-detail h3')?.textContent || ''
  }));
  await page.screenshot({ path: path.join(out, 'tables.png'), fullPage: true });
  await page.locator('.tabs button[data-tab="game"]').click(); await page.waitForTimeout(60);
  await page.locator('#reset-map').click(); await page.waitForTimeout(80);
  const afterReset = await page.evaluate(() => window.GMNH_SLICE.getState());

  await page.setViewportSize({ width: 1024, height: 768 }); await page.waitForTimeout(80);
  const overflow1024 = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
  await page.screenshot({ path: path.join(out, 'layout-1024.png'), fullPage: false });

  const result = {
    initial: { player: initial.player, inventory: initial.inventory, preview: initial.preview, world: initial.world }, summary,
    basisInitial, afterMove, afterReturn, basis90, playerAfterYaw90D, mapEditReadOnly,
    holdAfter300ms, holdAfter650ms, holdAfterRelease, cornerSetup, cornerBlocked,
    lockedAfterClick, lookStart: { yaw: lookStart.yaw, pitchDeg: lookStart.pitchDeg },
    afterRight: { yaw: afterRight.yaw, pitchDeg: afterRight.pitchDeg }, afterUp: { yaw: afterUp.yaw, pitchDeg: afterUp.pitchDeg }, lockedAfterMoves,
    altActive, centerFace, centerWorld, centerTarget, afterAltPlace, beforeAltMine, mineWorld, afterAltMine, altReleased, unlockedAfterEsc,
    candidate, unlockedHover, yawBeforeUnlockedClick, yawAfterUnlockedClick, unlockedEdit,
    jumpApex, jumpLanded, fallSetup, fallMid, fallLanded,
    inventoryInitial, hotbarSelected, glassCandidate, afterGlassPlace, afterShiftMove, afterBackpackClick,
    afterKiln: { found: afterKiln.found, inventory: afterKiln.inventory, preview: afterKiln.preview }, kilnMsg,
    tablesState, afterReset: { found: afterReset.found, inventory: afterReset.inventory, player: afterReset.player }, overflow1024, errors
  };
  fs.writeFileSync(path.join(out, 'browser-verification.json'), JSON.stringify(result, null, 2));
  console.log(JSON.stringify(result, null, 2));
  await browser.close();
}
main().catch((e) => { console.error(e); process.exit(1); });

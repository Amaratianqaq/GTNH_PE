// Optional local verification for the throwaway GMNH G5 ASCII-cube prototype.
// Usage: NODE_PATH=<path-to-node_modules-containing-playwright> node verify.cjs
// It captures screenshots and prints simple projection/readability statistics.
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const { pathToFileURL } = require('url');

const OUT = path.join(__dirname, 'screenshots');
fs.mkdirSync(OUT, { recursive: true });

async function main() {
  let browser;
  try {
    browser = await chromium.launch({ channel: 'chrome', headless: true });
  } catch (chromeError) {
    browser = await chromium.launch({ channel: 'msedge', headless: true });
  }
  const page = await browser.newPage({ viewport: { width: 1440, height: 1200 } });
  const errors = [];
  page.on('pageerror', (e) => errors.push(String(e)));
  await page.goto(pathToFileURL(path.join(__dirname, 'index.html')).href);
  await page.waitForFunction(() => window.gmnhAsciiPrototype && window.gmnhAsciiPrototype.identity);
  const api = 'window.gmnhAsciiPrototype';
  await page.evaluate(`${api}.setAuto(false)`);

  const angles = [
    [0, 30, 'default-orientation-0'],
    [90, 30, 'orientation-90'],
    [180, 30, 'orientation-180'],
    [270, 30, 'orientation-270']
  ];
  const stats = [];
  for (const [yaw, pitch, name] of angles) {
    await page.evaluate(([y, p]) => window.gmnhAsciiPrototype.setView(y, p, 18.5), [yaw, pitch]);
    await page.evaluate(() => window.gmnhAsciiPrototype.renderNow());
    await page.screenshot({ path: path.join(OUT, `${name}.png`), fullPage: false });
    if (name === 'default-orientation-0') {
      await page.locator('#cube').screenshot({ path: path.join(OUT, 'canvas-default.png') });
    }
    const info = await page.evaluate(() => {
      const p = window.gmnhAsciiPrototype;
      const s = p.getState();
      let minX = s.cols, maxX = -1, minY = s.rows, maxY = -1, hits = 0;
      for (let y = 0; y < s.rows; y++) {
        for (let x = 0; x < s.cols; x++) {
          if (p.hitAt(x, y)) {
            hits++;
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
          }
        }
      }
      return {
        yaw: s.yaw, pitch: s.pitch, distance: s.distance, hits,
        coverage: hits / (s.cols * s.rows),
        bboxWidth: maxX - minX + 1, bboxHeight: maxY - minY + 1,
        visibleTypes: p.visibleTypes()
      };
    });
    stats.push({ name, ...info });
  }

  // Average render time over repeated calls (no animation, deterministic).
  const timings = await page.evaluate(() => {
    const p = window.gmnhAsciiPrototype;
    p.setView(0, 30, 18.5);
    const times = [];
    for (let i = 0; i < 25; i++) times.push(p.renderNow());
    times.sort((a, b) => a - b);
    return { medianMs: times[Math.floor(times.length / 2)], minMs: times[0], maxMs: times[times.length - 1] };
  });

  // Interactions: click a hit cell, double-click to pick a layer, wheel zoom, drag.
  await page.evaluate(() => window.gmnhAsciiPrototype.setView(0, 30, 18.5));
  const hitCell = await page.evaluate(() => {
    const p = window.gmnhAsciiPrototype;
    const s = p.getState();
    for (let y = 0; y < s.rows; y++) for (let x = 0; x < s.cols; x++) {
      const h = p.hitAt(x, y);
      if (h && h.type === 'machine') return { x, y, h };
    }
    return null;
  });
  let clicked = null;
  if (hitCell) {
    await page.locator('#cube').scrollIntoViewIfNeeded();
    const box = await page.locator('#cube').boundingBox();
    const state = await page.evaluate(() => window.gmnhAsciiPrototype.getState());
    const px = box.x + (hitCell.x + 0.5) / state.cols * box.width;
    const py = box.y + (hitCell.y + 0.5) / state.rows * box.height;
    await page.mouse.click(px, py);
    clicked = await page.locator('#pick-info').textContent();
    await page.mouse.dblclick(px, py);
  }
  await page.locator('#reset-view').click();
  await page.locator('#layer-up').click();
  const layerText = await page.locator('#layer-value').textContent();
  await page.setViewportSize({ width: 1024, height: 768 });
  await page.evaluate(() => window.gmnhAsciiPrototype.setView(0, 30, 18.5));
  const overflow1024 = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
  await page.screenshot({ path: path.join(OUT, 'layout-1024x768.png'), fullPage: false });
  const result = { identity: await page.evaluate(() => window.gmnhAsciiPrototype.identity),
    stats, timings, hitCell, clicked, layerText, overflow1024, errors,
    screenshots: fs.readdirSync(OUT).sort() };
  fs.writeFileSync(path.join(OUT, 'verification.json'), JSON.stringify(result, null, 2));
  console.log(JSON.stringify(result, null, 2));
  await browser.close();
}
main().catch((e) => { console.error(e); process.exit(1); });

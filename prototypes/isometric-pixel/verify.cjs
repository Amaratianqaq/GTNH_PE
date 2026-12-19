// Optional verification for the GMNH v8 true-isometric continuous pixel preview.
// Usage: NODE_PATH=<path-to-node_modules-containing-playwright> node verify.cjs
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const { pathToFileURL } = require('url');

const OUT = path.join(__dirname, 'screenshots');
fs.mkdirSync(OUT, { recursive: true });

async function main() {
  let browser;
  try { browser = await chromium.launch({ channel: 'chrome', headless: true }); }
  catch (chromeError) { browser = await chromium.launch({ channel: 'msedge', headless: true }); }
  const page = await browser.newPage({ viewport: { width: 1440, height: 1100 } });
  const errors = [];
  page.on('pageerror', (e) => errors.push(String(e)));
  await page.goto(pathToFileURL(path.join(__dirname, 'index.html')).href);
  await page.waitForFunction(() => window.gmnhIsometricPreview && window.gmnhIsometricPreview.identity);
  await page.evaluate(() => window.gmnhIsometricPreview.setAuto(false));

  const angles = [-45, 0, 45, 90, 135, 180, 225, 270, 315, 17.3];
  const stats = [];
  for (const yaw of angles) {
    const name = `yaw-${String(yaw).replace('-', 'n').replace('.', '_')}`;
    await page.evaluate((y) => window.gmnhIsometricPreview.setYaw(y), yaw);
    await page.evaluate(() => window.gmnhIsometricPreview.renderNow());
    await page.screenshot({ path: path.join(OUT, `preview-${name}.png`), fullPage: false });
    await page.locator('#cube').screenshot({ path: path.join(OUT, `canvas-${name}.png`) });
    const info = await page.evaluate(() => {
      const p = window.gmnhIsometricPreview;
      const s = p.getState();
      const c = document.getElementById('cube');
      const x = c.getContext('2d').getImageData(0, 0, c.width, c.height).data;
      let nonBg = 0, total = c.width * c.height;
      for (let i = 0; i < x.length; i += 4) {
        if (x[i] > 12 || x[i + 1] > 24 || x[i + 2] > 28) nonBg++;
      }
      return { yaw: s.yaw, yawNormalized: s.yawNormalized, faceCount: s.faceCount,
        visibleTypes: s.visibleTypes, nonBackgroundFraction: nonBg / total };
    });
    stats.push({ name, ...info });
  }

  // Verify the unit-cube silhouette at yaw=-45° is a regular hexagon in screen pixels.
  const hexagon = await page.evaluate(() => {
    const p = window.gmnhIsometricPreview;
    p.setYaw(-45);
    const c = p.getCamera();
    const norm = (a) => { const l = Math.hypot(...a); return a.map((v) => v / l); };
    const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
    const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    const yaw = c.yaw * Math.PI / 180;
    const ce = Math.cos(c.elevationDeg * Math.PI / 180), se = Math.sin(c.elevationDeg * Math.PI / 180);
    const toCam = [ce * Math.cos(yaw), ce * Math.sin(yaw), se];
    const forward = toCam.map((v) => -v);
    const right = norm(cross(forward, [0, 0, 1]));
    const up = norm(cross(right, forward));
    const pc = (x, y, z) => [dot([x - .5, y - .5, z - .5], right) * c.scale, -dot([x - .5, y - .5, z - .5], up) * c.scale];
    const pts = []; for (const x of [0, 1]) for (const y of [0, 1]) for (const z of [0, 1]) pts.push(pc(x, y, z));
    pts.sort((a, b) => a[0] - b[0] || a[1] - b[1]);
    const cr = (o, a, b) => (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    const lower = []; for (const pt of pts) { while (lower.length >= 2 && cr(lower[lower.length - 2], lower[lower.length - 1], pt) <= 0) lower.pop(); lower.push(pt); }
    const upper = []; for (const pt of pts.slice().reverse()) { while (upper.length >= 2 && cr(upper[upper.length - 2], upper[upper.length - 1], pt) <= 0) upper.pop(); upper.push(pt); }
    const hull = lower.slice(0, -1).concat(upper.slice(0, -1));
    const sides = hull.map((pt, i) => { const q = hull[(i + 1) % hull.length]; return Math.hypot(q[0] - pt[0], q[1] - pt[1]); });
    const angles = hull.map((pt, i) => {
      const a = hull[(i + hull.length - 1) % hull.length], b = hull[(i + 1) % hull.length];
      const v1 = [a[0] - pt[0], a[1] - pt[1]], v2 = [b[0] - pt[0], b[1] - pt[1]];
      const d = Math.max(-1, Math.min(1, (v1[0] * v2[0] + v1[1] * v2[1]) / Math.hypot(...v1) / Math.hypot(...v2)));
      return Math.acos(d) * 180 / Math.PI;
    });
    return { hull: hull.map((pt) => pt.map((v) => +v.toFixed(3))), sideLengths: sides.map((v) => +v.toFixed(3)),
      sideSpread: +(Math.max(...sides) - Math.min(...sides)).toFixed(6), anglesDeg: angles.map((v) => +v.toFixed(3)),
      elevationDeg: c.elevationDeg };
  });

  const timings = await page.evaluate(() => {
    const p = window.gmnhIsometricPreview;
    p.setYaw(-45);
    const times = [];
    for (let i = 0; i < 25; i++) times.push(p.renderNow());
    times.sort((a, b) => a - b);
    return { medianMs: times[Math.floor(times.length / 2)], minMs: times[0], maxMs: times[times.length - 1] };
  });

  await page.evaluate(() => window.gmnhIsometricPreview.setYaw(-45));
  await page.locator('#cube').scrollIntoViewIfNeeded();
  const pickable = await page.evaluate(() => window.gmnhIsometricPreview.pickableFaceOfType('machine'));
  const box = await page.locator('#cube').boundingBox();
  let clicked = null, layerText = null;
  if (pickable) {
    const x = box.x + pickable.centroid[0] / 720 * box.width;
    const y = box.y + pickable.centroid[1] / 620 * box.height;
    await page.mouse.click(x, y);
    clicked = await page.locator('#pick-info').textContent();
    await page.mouse.dblclick(x, y);
    layerText = await page.locator('#layer-value').textContent();
  }
  await page.locator('#reset-view').click();
  await page.locator('#layer-up').click();
  const layerAfterUp = await page.locator('#layer-value').textContent();
  const yawAfterReset = await page.evaluate(() => window.gmnhIsometricPreview.getState().yawNormalized);

  await page.setViewportSize({ width: 1024, height: 768 });
  await page.evaluate(() => window.gmnhIsometricPreview.setYaw(-45));
  const overflow1024 = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 1);
  await page.screenshot({ path: path.join(OUT, 'layout-1024x768.png'), fullPage: false });

  const result = {
    identity: await page.evaluate(() => window.gmnhIsometricPreview.identity),
    stats, hexagon, timings, pickable, clicked, layerText, layerAfterUp, yawAfterReset, overflow1024, errors,
    screenshots: fs.readdirSync(OUT).sort()
  };
  fs.writeFileSync(path.join(OUT, 'verification.json'), JSON.stringify(result, null, 2));
  console.log(JSON.stringify(result, null, 2));
  await browser.close();
}
main().catch((e) => { console.error(e); process.exit(1); });

(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};

  const VIEW_W = 720, VIEW_H = 620;
  const S = 36;
  const T = S / Math.sqrt(3);
  const H = 2 * S / Math.sqrt(3);
  const OX = 360, OY = 312;
  const SCALE = S * Math.SQRT2;
  const ELEVATION = Math.asin(1 / Math.sqrt(3));
  const DEFAULT_PITCH = ELEVATION * 180 / Math.PI;
  const MIN_PITCH = 10, MAX_PITCH = 80;
  const DEFAULT_YAW = -45;
  const norm3 = (a) => { const l = Math.hypot(a[0], a[1], a[2]) || 1; return [a[0] / l, a[1] / l, a[2] / l]; };
  const cross3 = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
  const dot3 = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  const clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));
  const UNIT8 = [[1, 0], [1, 1], [0, 1], [-1, 1], [-1, 0], [-1, -1], [0, -1], [1, -1]];
  // 把屏幕上的连续方向吸附到地图格可走的最近 8 向（含斜向）。
  function snap8(x, y) {
    let best = UNIT8[0], bestDot = -Infinity;
    for (const d of UNIT8) {
      const q = (d[0] * x + d[1] * y) / Math.hypot(d[0], d[1]);
      if (q > bestDot) { bestDot = q; best = d; }
    }
    return [best[0], best[1]];
  }

  function cameraParts(yawDeg, pitchDeg) {
    const yaw = yawDeg * Math.PI / 180;
    const pitch = (pitchDeg === undefined ? DEFAULT_PITCH : pitchDeg) * Math.PI / 180;
    const ce = Math.cos(pitch), se = Math.sin(pitch);
    const toCamera = [ce * Math.cos(yaw), ce * Math.sin(yaw), se];
    const forward = toCamera.map((v) => -v);
    const right = norm3(cross3(forward, [0, 0, 1]));
    const up = norm3(cross3(right, forward));
    return { yaw, toCamera, forward, right, up };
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
    let h = Math.imul(a + 11, 374761393) ^ Math.imul(b + 17, 668265263) ^ Math.imul(c + 23, 2147483647) ^ Math.imul(d + 29, 1274126177);
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
  }
  function rgb(base, factor) {
    return `rgb(${Math.round(clamp(base[0] * factor, 0, 255))},${Math.round(clamp(base[1] * factor, 0, 255))},${Math.round(clamp(base[2] * factor, 0, 255))})`;
  }
  function tracePoly(ctx, points) {
    ctx.beginPath(); ctx.moveTo(points[0][0], points[0][1]);
    for (let i = 1; i < points.length; i++) ctx.lineTo(points[i][0], points[i][1]);
    ctx.closePath();
  }
  function onFace(poly, s, t) {
    const tx = poly[0][0] + (poly[1][0] - poly[0][0]) * s, ty = poly[0][1] + (poly[1][1] - poly[0][1]) * s;
    const bx = poly[3][0] + (poly[2][0] - poly[3][0]) * s, by = poly[3][1] + (poly[2][1] - poly[3][1]) * s;
    return [tx + (bx - tx) * t, ty + (by - ty) * t];
  }

  /**
   * 以画布中心为原点渲染 N×N×N 局部方块（默认7³）的真等距像素预览。
   * 方块颜色/材质引用 GMNH.BlockLibrary；只画面对相机的暴露面，按深度从远到近。
   */
  class PixelPreview {
    constructor(canvas, blockLibrary) {
      this.canvas = canvas;
      this.ctx = canvas.getContext('2d');
      this.blockLibrary = blockLibrary || root.GMNH.BlockLibrary;
      this.size = 7;
      this.volume = new Array(7 * 7 * 7).fill('air');
      this.yaw = DEFAULT_YAW;
      this.pitchDeg = DEFAULT_PITCH;
      this.autoRotate = false;
      this.hoverId = null;
      this.lastRenderMs = 0;
      this.frames = 0;
      this.lastTime = performance.now();
      this._raf = null;
    }
    at(x, y, z) {
      if (x < 0 || y < 0 || z < 0 || x >= this.size || y >= this.size || z >= this.size) return 'air';
      return this.volume[(z * this.size + y) * this.size + x];
    }
    getBlockDef(id) { return this.blockLibrary.get(id) || { id, name: id, color: [180, 180, 180], tags: [] }; }
    setVolume(volume, size) {
      this.size = size || Math.round(Math.cbrt(volume.length));
      this.volume = volume;
      this.hoverId = null;
      this.render();
      return this;
    }
    project(p, cam) {
      const c = this.size / 2;
      const d = [p[0] - c, p[1] - c, p[2] - c];
      return [OX + dot3(d, cam.right) * SCALE, OY - dot3(d, cam.up) * SCALE];
    }
    faceColor(def, face, cam) {
      let factor;
      if (face.normal[2] > 0.5) factor = 1.06;
      else if (face.normal[2] < -0.5) factor = 0.48;
      else factor = 0.73 + 0.14 * (face.normal[0] * cam.right[0] + face.normal[1] * cam.right[1]);
      return rgb(def.color, factor);
    }
    drawDetail(poly, def, id) {
      const ctx = this.ctx;
      ctx.save(); tracePoly(ctx, poly); ctx.clip();
      const seed = id * 31 + 7;
      if (id === 'water' || id === 'lava') {
        ctx.strokeStyle = id === 'water' ? 'rgba(210,246,255,.55)' : 'rgba(255,238,170,.62)'; ctx.lineWidth = 2;
        for (let i = 0; i < 3; i++) {
          const t = .24 + i * .24 + hash4(seed, i, 2, 0) * .04;
          const a = onFace(poly, .1 + hash4(seed, i, 3, 0) * .15, t), b = onFace(poly, .62 + hash4(seed, i, 4, 0) * .22, t);
          ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); ctx.stroke();
        }
      } else if (id === 'oak_log') {
        ctx.strokeStyle = 'rgba(60,36,20,.55)'; ctx.lineWidth = 2;
        for (const s of [.32, .68]) { const a = onFace(poly, s, .08), b = onFace(poly, s, .94); ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]); ctx.stroke(); }
      } else if (id === 'stone_kiln_controller' || def.category === 'hatch' || id === 'machine_casing') {
        // 机器/控制器/舱口：暗色面板 + 亮灯或铆钉，让结构件在预览里一眼可辨。
        const panel = [onFace(poly, .2, .2), onFace(poly, .8, .2), onFace(poly, .8, .8), onFace(poly, .2, .8)];
        tracePoly(ctx, panel); ctx.fillStyle = 'rgba(40,47,45,.86)'; ctx.fill();
        const led = onFace(poly, .5, .5);
        ctx.fillStyle = id === 'stone_kiln_controller' ? 'rgba(255,238,156,.96)' : 'rgba(133,234,217,.9)';
        ctx.fillRect(led[0] - 2, led[1] - 2, 4, 4);
      } else {
        const count = 3;
        for (let i = 0; i < count; i++) {
          const s = .14 + hash4(seed, i, 1, 0) * .72, t = .14 + hash4(seed, i, 2, 0) * .72;
          const p = onFace(poly, s, t);
          ctx.fillStyle = i % 2 ? 'rgba(255,255,255,.16)' : 'rgba(0,0,0,.20)';
          ctx.fillRect(Math.round(p[0]) - 1, Math.round(p[1]) - 1, 3, 2);
        }
      }
      ctx.restore();
    }
    render() {
      const t0 = performance.now();
      const ctx = this.ctx, cam = cameraParts(this.yaw, this.pitchDeg), size = this.size;
      ctx.setTransform(1, 0, 0, 1, 0, 0);
      ctx.fillStyle = '#061014'; ctx.fillRect(0, 0, VIEW_W, VIEW_H);
      ctx.save(); ctx.beginPath(); ctx.ellipse(OX, OY + size * T + 6, 180, 44, 0, 0, Math.PI * 2); ctx.fillStyle = 'rgba(0,0,0,.28)'; ctx.fill(); ctx.restore();

      const faces = [];
      for (let z = 0; z < size; z++) for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
        const id = this.at(x, y, z);
        if (id === 'air') continue;
        const cellId = (z * size + y) * size + x;
        for (let si = 0; si < FACE_SPECS.length; si++) {
          const spec = FACE_SPECS[si], n = spec.normal;
          if (dot3(n, cam.toCamera) <= 1e-6) continue;
          if (this.at(x + n[0], y + n[1], z + n[2]) !== 'air') continue;
          const corners = spec.corners(x, y, z);
          const center = [0, 0, 0];
          for (const p of corners) { center[0] += p[0] / 4; center[1] += p[1] / 4; center[2] += p[2] / 4; }
          faces.push({ id: cellId * 10 + si, type: id, normal: n, lx: x, ly: y, lz: z, poly: corners.map((p) => this.project(p, cam)), depth: dot3(center, cam.toCamera) });
        }
      }
      faces.sort((a, b) => a.depth - b.depth);
      this.lastFaces = faces;
      for (const f of faces) {
        const def = this.getBlockDef(f.type);
        tracePoly(ctx, f.poly); ctx.fillStyle = this.faceColor(def, f, cam); ctx.fill();
        this.drawDetail(f.poly, def, f.id);
        tracePoly(ctx, f.poly); ctx.strokeStyle = 'rgba(3,12,16,.96)'; ctx.lineWidth = 2; ctx.lineJoin = 'round'; ctx.stroke();
        if (f.normal[2] > 0.5) {
          ctx.beginPath(); ctx.moveTo(f.poly[0][0], f.poly[0][1]); ctx.lineTo(f.poly[1][0], f.poly[1][1]);
          ctx.strokeStyle = 'rgba(255,250,222,.38)'; ctx.lineWidth = 1.5; ctx.stroke();
        }
      }
      if (this.hoverId !== null) {
        const hf = this.lastFaces.find((f) => f.id === this.hoverId);
        if (hf) { tracePoly(ctx, hf.poly); ctx.strokeStyle = '#fff2b2'; ctx.lineWidth = 3; ctx.stroke(); }
      }
      // 角色标记：体积中心的金色菱形 + 暗色圆心。
      ctx.save(); ctx.translate(OX, OY);
      ctx.beginPath(); ctx.moveTo(0, -17); ctx.lineTo(15, 0); ctx.lineTo(0, 17); ctx.lineTo(-15, 0); ctx.closePath();
      ctx.fillStyle = 'rgba(241,197,106,.95)'; ctx.fill(); ctx.strokeStyle = '#0a1313'; ctx.lineWidth = 3; ctx.stroke();
      ctx.beginPath(); ctx.arc(0, 0, 4, 0, Math.PI * 2); ctx.fillStyle = '#152015'; ctx.fill(); ctx.restore();
      this.lastRenderMs = performance.now() - t0; this.frames++;
      return this.lastRenderMs;
    }
    setYaw(yaw) { this.yaw = Number(yaw) || 0; this.render(); }
    stepYaw(delta) { this.yaw += delta; this.render(); }
    setPitch(pitch) { this.pitchDeg = clamp(Number(pitch) || 0, MIN_PITCH, MAX_PITCH); this.render(); }
    stepPitch(delta) { this.pitchDeg = clamp(this.pitchDeg + delta, MIN_PITCH, MAX_PITCH); this.render(); }
    setView(yaw, pitch) { this.yaw = Number(yaw) || 0; if (pitch !== undefined) this.pitchDeg = clamp(Number(pitch) || 0, MIN_PITCH, MAX_PITCH); this.render(); }
    /** 鼠标滑动：向右=yaw减小(逆时针)；向上=抬头（俯角减小，更像在“向上看”）。 */
    look(dx, dy) { this.yaw -= dx * 0.28; this.pitchDeg = clamp(this.pitchDeg + dy * 0.18, MIN_PITCH, MAX_PITCH); this.render(); }
    reset() { this.yaw = DEFAULT_YAW; this.pitchDeg = DEFAULT_PITCH; this.autoRotate = false; this.hoverId = null; this.render(); }
    setAuto(value) { this.autoRotate = Boolean(value); return this.autoRotate; }
    /**
     * 相对于当前预览朝向的 WASD 世界方向。
     * W/S = 屏幕上方/下方在世界水平面上的投影；D/A = 屏幕右方/左方。
     * 地图格只能走整数步，因此吸附到最近的 8 向。
     */
    getMovementBasis() {
      const cam = cameraParts(this.yaw, this.pitchDeg);
      const forward = snap8(cam.up[0], cam.up[1]);
      const right = snap8(cam.right[0], cam.right[1]);
      return { forward, back: [-forward[0], -forward[1]], right, left: [-right[0], -right[1]] };
    }
    hitAtPoint(x, y) {
      if (!this.lastFaces) return null;
      for (let i = this.lastFaces.length - 1; i >= 0; i--) {
        const f = this.lastFaces[i];
        let inside = false;
        for (let a = 0, b = f.poly.length - 1; a < f.poly.length; b = a++) {
          const xi = f.poly[a][0], yi = f.poly[a][1], xj = f.poly[b][0], yj = f.poly[b][1];
          if (((yi > y) !== (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) inside = !inside;
        }
        if (inside) return { id: f.id, type: f.type, normal: f.normal.slice(), lx: f.lx, ly: f.ly, lz: f.lz, poly: f.poly };
      }
      return null;
    }
    start() {
      const loop = (now) => {
        const dt = Math.min(.05, (now - this.lastTime) / 1000); this.lastTime = now;
        if (this.autoRotate) { this.yaw -= dt * 22; this.render(); }
        this._raf = requestAnimationFrame(loop);
      };
      this.lastTime = performance.now(); this._raf = requestAnimationFrame(loop);
    }
    getState() { return { yaw: this.yaw, yawNormalized: ((this.yaw % 360) + 360) % 360, pitchDeg: this.pitchDeg, autoRotate: this.autoRotate, size: this.size, faceCount: this.lastFaces ? this.lastFaces.length : 0, lastRenderMs: this.lastRenderMs, frames: this.frames }; }
  }

  root.GMNH.PixelPreview = PixelPreview;
  root.GMNH.PreviewConstants = { VIEW_W, VIEW_H, S, T, H, OX, OY, SCALE, ELEVATION, DEFAULT_PITCH, MIN_PITCH, MAX_PITCH, DEFAULT_YAW };
})(typeof globalThis !== 'undefined' ? globalThis : this);

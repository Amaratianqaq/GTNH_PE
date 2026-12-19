(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};

  function hash01(x, y, seed) {
    let h = Math.imul(x + 101, 374761393) ^ Math.imul(y + 211, 668265263) ^ Math.imul(seed + 17, 1274126177);
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
  }

  // 初步地图：有限的石质地形。地面四层石头（z=0..3），部分柱体在 z=4 再凸出一块石头。
  // 高度层都是 stone/air，目标只是验证地图交互与立体预览更新。
  const BASE_Z = 4;
  class StoneWorld {
    constructor(options) {
      const o = options || {};
      this.width = o.width || 32;
      this.depth = o.depth || 24;
      this.height = o.height || 8;
      this.seed = o.seed === undefined ? 20261219 : o.seed;
      this.baseHeight = o.baseHeight || BASE_Z;
      this.bumpChance = o.bumpChance === undefined ? 0.18 : o.bumpChance;
      this.bumpClearRadius = o.bumpClearRadius === undefined ? 2 : o.bumpClearRadius;
      this.blocks = new Array(this.width * this.depth * this.height).fill('air');
      this.player = { x: Math.floor(this.width / 2), y: Math.floor(this.depth / 2), z: BASE_Z };
      this.reset();
    }
    index(x, y, z) { return (z * this.depth + y) * this.width + x; }
    inBounds(x, y, z) { return x >= 0 && x < this.width && y >= 0 && y < this.depth && z >= 0 && z < this.height; }
    /** 越界返回 null（检测器据此拒绝越界结构）；渲染时把它当 air。 */
    getBlock(x, y, z) { return this.inBounds(x, y, z) ? this.blocks[this.index(x, y, z)] : null; }
    setBlock(x, y, z, id) {
      if (!this.inBounds(x, y, z)) return false;
      if (root.GMNH.BlockLibrary && !root.GMNH.BlockLibrary.has(id)) throw new Error('未知方块: ' + id);
      this.blocks[this.index(x, y, z)] = id;
      return true;
    }
    isSolid(id) {
      if (!id || id === 'air') return false;
      const def = root.GMNH.BlockLibrary && root.GMNH.BlockLibrary.get(id);
      return def ? Boolean(def.solid) : true;
    }
    isSolidAt(x, y, z) {
      const id = this.getBlock(x, y, z);
      return id !== null && this.isSolid(id);
    }
    /** 玩家脚下是否有固体支撑（z-1 处为固体方块）。 */
    hasSupport(x, y, z) { return z > 0 && this.isSolidAt(x, y, z - 1); }
    /** 生成石质地面的“凸柱”位置：确定、可复现、玩家出生周围 2 格清空。 */
    bumpAt(x, y) {
      if (Math.abs(x - this.player.x) <= this.bumpClearRadius && Math.abs(y - this.player.y) <= this.bumpClearRadius) return false;
      return hash01(x, y, this.seed) < this.bumpChance;
    }
    reset() {
      this.blocks.fill('air');
      this.player = { x: Math.floor(this.width / 2), y: Math.floor(this.depth / 2), z: BASE_Z };
      for (let y = 0; y < this.depth; y++) for (let x = 0; x < this.width; x++) {
        for (let z = 0; z < this.baseHeight; z++) this.setBlock(x, y, z, 'stone');
        if (this.bumpAt(x, y)) this.setBlock(x, y, BASE_Z, 'stone');
      }
      return this;
    }
    /** 检查玩家能否移动到同高度目标（越界或固体阻挡）。 */
    canStand(x, y, z) { return this.getBlock(x, y, z) === 'air'; }
    /**
     * 玩家单步移动检查。斜向一步只有目标与两条正交邻格都为 air 才允许，
     * 防止从两块石头的对角缝隙“穿墙角”。
     */
    canMovePlayer(dx, dy) {
      if (!Number.isInteger(dx) || !Number.isInteger(dy) || Math.abs(dx) > 1 || Math.abs(dy) > 1 || (dx === 0 && dy === 0)) return false;
      const x = this.player.x, y = this.player.y, z = this.player.z;
      if (!this.canStand(x + dx, y + dy, z)) return false;
      if (dx !== 0 && dy !== 0) {
        if (!this.canStand(x + dx, y, z) || !this.canStand(x, y + dy, z)) return false;
      }
      return true;
    }
    movePlayer(dx, dy) {
      if (!this.canMovePlayer(dx, dy)) return false;
      this.player.x += dx; this.player.y += dy;
      return true;
    }
    /** 跳跃只升高一格；头顶（z+1）必须是非固体。 */
    canJumpUp(x, y, z) {
      const above = this.getBlock(x, y, z + 1);
      return above !== null && !this.isSolid(above);
    }
    countBlock(id) { let n = 0; for (const b of this.blocks) if (b === id) n++; return n; }
    scan(fn) {
      for (let z = 0; z < this.height; z++) for (let y = 0; y < this.depth; y++) for (let x = 0; x < this.width; x++) {
        const ret = fn(x, y, z, this.getBlock(x, y, z));
        if (ret === false) return false;
      }
      return true;
    }
    /**
     * 以玩家为中心取一个局部立方体（预览用）。越界按 air。
     * radius=3 -> 7×7×7，索引顺序 [z][y][x]。
     */
    localCube(radius) {
      const r = radius === undefined ? 3 : radius;
      const size = r * 2 + 1;
      const out = new Array(size * size * size);
      for (let z = 0; z < size; z++) for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
        const wx = this.player.x - r + x, wy = this.player.y - r + y, wz = this.player.z - r + z;
        out[(z * size + y) * size + x] = this.getBlock(wx, wy, wz) || 'air';
      }
      return out;
    }
    clone() {
      const w = new StoneWorld({ width: 1, depth: 1, height: 1 });
      w.width = this.width; w.depth = this.depth; w.height = this.height; w.seed = this.seed; w.baseHeight = this.baseHeight;
      w.blocks = this.blocks.slice(); w.player = { ...this.player };
      return w;
    }
  }

  root.GMNH.StoneWorld = StoneWorld;
  if (typeof module === 'object' && module.exports) module.exports = StoneWorld;
})(typeof globalThis !== 'undefined' ? globalThis : this);

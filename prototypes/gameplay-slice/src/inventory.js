(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};

  // 物品栏（hotbar，前9格）+ 背包（backpack，后27格）的纯数据模型。
  // 每格是 null 或 { itemId, count }；堆叠上限来自物品表的 stackSize。
  class Inventory {
    constructor(options) {
      const o = options || {};
      this.hotbarSize = o.hotbarSize || 9;
      this.backpackSize = o.backpackSize || 27;
      this.totalSize = this.hotbarSize + this.backpackSize;
      this.slots = new Array(this.totalSize).fill(null);
      this.selected = 0;
      this.stackSizeOf = o.stackSizeOf || (() => 64);
    }
    cloneSlot(s) { return s ? { itemId: s.itemId, count: s.count } : null; }
    inRange(index) { return Number.isInteger(index) && index >= 0 && index < this.totalSize; }
    getSlot(index) { return this.inRange(index) ? this.cloneSlot(this.slots[index]) : null; }
    hotbar() { return this.slots.slice(0, this.hotbarSize).map((s) => this.cloneSlot(s)); }
    backpack() { return this.slots.slice(this.hotbarSize).map((s) => this.cloneSlot(s)); }
    count(itemId) { let n = 0; for (const s of this.slots) if (s && s.itemId === itemId) n += s.count; return n; }
    select(index) {
      if (!Number.isInteger(index) || index < 0 || index >= this.hotbarSize) return false;
      this.selected = index; return true;
    }
    selectedSlot() { return this.getSlot(this.selected); }
    setSlot(index, itemId, count) {
      if (!this.inRange(index)) throw new Error('物品栏槽位非法: ' + index);
      if (!itemId || count <= 0) { this.slots[index] = null; return null; }
      const max = this.stackSizeOf(itemId);
      if (count > max) throw new Error(`槽位 ${index} 数量 ${count} 超过堆叠上限 ${max}`);
      this.slots[index] = { itemId, count };
      return this.getSlot(index);
    }
    /** 先补已有堆叠，再用空槽；前9格优先于背包，返回未能放入的剩余数量。 */
    add(itemId, count) {
      let remaining = Math.max(0, Math.floor(count));
      const max = Math.max(1, this.stackSizeOf(itemId));
      for (let i = 0; i < this.totalSize && remaining > 0; i++) {
        const s = this.slots[i];
        if (s && s.itemId === itemId && s.count < max) {
          const n = Math.min(max - s.count, remaining); s.count += n; remaining -= n;
        }
      }
      for (let i = 0; i < this.totalSize && remaining > 0; i++) {
        if (!this.slots[i]) {
          const n = Math.min(max, remaining); this.slots[i] = { itemId, count: n }; remaining -= n;
        }
      }
      return remaining;
    }
    remove(itemId, count) {
      let remaining = Math.max(0, Math.floor(count));
      if (this.count(itemId) < remaining) return false;
      for (let i = 0; i < this.totalSize && remaining > 0; i++) {
        const s = this.slots[i];
        if (s && s.itemId === itemId) {
          const n = Math.min(s.count, remaining); s.count -= n; remaining -= n;
          if (s.count === 0) this.slots[i] = null;
        }
      }
      return true;
    }
    consumeSelected(count) {
      const n = Math.max(1, Math.floor(count || 1));
      const s = this.slots[this.selected];
      if (!s || s.count < n) return false;
      s.count -= n; if (s.count === 0) this.slots[this.selected] = null;
      return true;
    }
    /** 在 [start,end) 内找能接收 itemId 的目标：优先已有同物品且可堆叠的槽，其次空槽。 */
    findDestination(itemId, start, end) {
      const lo = start === undefined ? 0 : start;
      const hi = end === undefined ? this.totalSize : end;
      const max = Math.max(1, this.stackSizeOf(itemId));
      for (let i = lo; i < hi; i++) {
        const s = this.slots[i];
        if (s && s.itemId === itemId && s.count < max) return i;
      }
      for (let i = lo; i < hi; i++) if (!this.slots[i]) return i;
      return -1;
    }
    /** 在两槽之间移动/合并；不同物品则交换；空源返回 false。 */
    moveStack(from, to) {
      if (!this.inRange(from) || !this.inRange(to) || from === to) return false;
      const src = this.slots[from];
      if (!src) return false;
      const dest = this.slots[to];
      if (!dest) { this.slots[to] = src; this.slots[from] = null; return true; }
      if (dest.itemId === src.itemId) {
        const max = Math.max(1, this.stackSizeOf(src.itemId));
        const room = Math.max(0, max - dest.count);
        if (room > 0) {
          const n = Math.min(room, src.count); dest.count += n; src.count -= n;
          if (src.count === 0) this.slots[from] = null;
        }
        return true;
      }
      this.slots[to] = src; this.slots[from] = dest; return true;
    }
  }

  root.GMNH.Inventory = Inventory;
  if (typeof module === 'object' && module.exports) module.exports = Inventory;
})(typeof globalThis !== 'undefined' ? globalThis : this);

(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};

  const ROLE_LABELS = Object.freeze({
    structure: '结构方块', controller: '控制器', item_input: '物品输入', item_output: '物品输出',
    energy_input: '能源输入', energy_output: '能源输出', fluid_input: '流体输入', fluid_output: '流体输出',
    muffler: '消音/排气', maintenance: '维护', air: '空腔', wildcard: '任意结构方块'
  });
  const ROLES = Object.keys(ROLE_LABELS);
  const ID_RE = /^[a-z][a-z0-9_]*$/;
  const BUILTIN_STATIONS = new Set(['hand', 'crafting_table']);

  function fail(msg) { throw new Error('[GMNH 内容表] ' + msg); }
  function isObj(v) { return v !== null && typeof v === 'object' && !Array.isArray(v); }
  function posObj(p, label) {
    if (Array.isArray(p) && p.length === 3) p = { x: p[0], y: p[1], z: p[2] };
    if (!isObj(p) || ![p.x, p.y, p.z].every(Number.isFinite)) fail(`${label || '位置'}必须是 {x,y,z} 或 [x,y,z]`);
    return { x: Math.trunc(p.x), y: Math.trunc(p.y), z: Math.trunc(p.z) };
  }
  function countBy(arr, fn) {
    const out = {};
    for (const a of arr) { const k = fn(a); out[k] = (out[k] || 0) + 1; }
    return out;
  }
  function rotate(dx, dy, facing) {
    switch (((facing % 4) + 4) % 4) {
      case 0: return [dx, dy];
      case 1: return [-dy, dx];
      case 2: return [-dx, -dy];
      default: return [dy, -dx];
    }
  }

  class GameTables {
    constructor(seed) {
      const s = seed || {};
      this.blockLibrary = s.blockLibrary || root.GMNH.BlockLibrary;
      if (!this.blockLibrary || !this.blockLibrary.byId) fail('缺少方块库');
      this.blocks = this.blockLibrary.byId;
      this.blockList = this.blockLibrary.all;
      this.blockTags = this.blockLibrary.tagsIndex;
      this.items = new Map();
      this.recipes = new Map();
      this.multiblocks = new Map();
      // 多方块先注册，配方才可引用多方块作为 station。
      for (const item of s.items || []) this.registerItem(item);
      for (const mb of s.multiblocks || []) this.registerMultiblock(mb);
      for (const recipe of s.recipes || []) this.registerRecipe(recipe);
    }

    // ---------- 方块搜索（委托给主体方块库） ----------
    searchBlocks(query, options) { return this.blockLibrary.search(query, options); }

    // ---------- 物品表 ----------
    registerItem(item) {
      if (!isObj(item)) fail('物品必须是对象');
      if (typeof item.id !== 'string' || !ID_RE.test(item.id)) fail(`物品 id 非法: ${item.id}`);
      if (this.items.has(item.id)) fail(`物品 id 重复: ${item.id}`);
      if (typeof item.name !== 'string' || !item.name.trim()) fail(`物品 ${item.id} 缺少名称`);
      const stackSize = item.stackSize === undefined ? 64 : item.stackSize;
      if (!Number.isInteger(stackSize) || stackSize < 1 || stackSize > 999) fail(`物品 ${item.id} 的 stackSize 非法`);
      if (item.placeBlock !== undefined && !this.blocks.has(item.placeBlock)) fail(`物品 ${item.id} 的 placeBlock 不存在: ${item.placeBlock}`);
      if (item.color !== undefined && (!Array.isArray(item.color) || item.color.length !== 3 || !item.color.every(Number.isFinite))) fail(`物品 ${item.id} 的 color 必须是 [r,g,b]`);
      const copy = { ...item, stackSize, tags: (item.tags || []).slice(), color: (item.color || [255, 255, 255]).slice() };
      this.items.set(copy.id, copy);
      return copy;
    }
    getItem(id) { return this.items.get(id) || null; }

    // ---------- 配方表 ----------
    registerRecipe(recipe) {
      if (!isObj(recipe)) fail('配方必须是对象');
      if (typeof recipe.id !== 'string' || !ID_RE.test(recipe.id)) fail(`配方 id 非法: ${recipe.id}`);
      if (this.recipes.has(recipe.id)) fail(`配方 id 重复: ${recipe.id}`);
      if (typeof recipe.name !== 'string' || !recipe.name.trim()) fail(`配方 ${recipe.id} 缺少名称`);
      if (typeof recipe.station !== 'string' || !recipe.station) fail(`配方 ${recipe.id} 缺少 station`);
      if (!BUILTIN_STATIONS.has(recipe.station) && !this.multiblocks.has(recipe.station)) {
        fail(`配方 ${recipe.id} 的 station 不存在: ${recipe.station}（须为 hand / crafting_table / 已注册多方块）`);
      }
      for (const side of ['inputs', 'outputs']) {
        const rows = recipe[side];
        if (!Array.isArray(rows) || rows.length === 0) fail(`配方 ${recipe.id} 的 ${side} 必须是非空数组`);
        const seen = new Set();
        for (const row of rows) {
          if (!isObj(row) || typeof row.item !== 'string' || !this.items.has(row.item)) fail(`配方 ${recipe.id} 的 ${side} 引用未知物品: ${row && row.item}`);
          if (!Number.isInteger(row.count) || row.count < 1) fail(`配方 ${recipe.id} 的 ${side} 数量必须是正整数`);
          if (seen.has(row.item)) fail(`配方 ${recipe.id} 的 ${side} 物品重复: ${row.item}`);
          seen.add(row.item);
        }
      }
      if (!Number.isFinite(recipe.durationTicks) || recipe.durationTicks <= 0) fail(`配方 ${recipe.id} 的 durationTicks 必须为正数`);
      if (recipe.energyPerTick !== undefined && (!Number.isFinite(recipe.energyPerTick) || recipe.energyPerTick < 0)) fail(`配方 ${recipe.id} 的 energyPerTick 必须 >=0`);
      const copy = {
        ...recipe,
        inputs: recipe.inputs.map((r) => ({ item: r.item, count: r.count })),
        outputs: recipe.outputs.map((r) => ({ item: r.item, count: r.count })),
        energyPerTick: recipe.energyPerTick || 0,
        tags: (recipe.tags || []).slice()
      };
      this.recipes.set(copy.id, copy);
      return copy;
    }
    getRecipe(id) { return this.recipes.get(id) || null; }

    // ---------- 多方块结构注册器 ----------
    _validateAccept(accept, char, role) {
      if (!isObj(accept)) fail(`parts.${char}.accept 必须是对象`);
      const n = { blocks: [], tags: [], anySolid: Boolean(accept.anySolid) };
      if (accept.blocks !== undefined) {
        if (!Array.isArray(accept.blocks) || accept.blocks.length === 0) fail(`parts.${char}.accept.blocks 必须是非空数组`);
        for (const id of accept.blocks) { if (!this.blocks.has(id)) fail(`parts.${char}.accept 引用了未知方块: ${id}`); n.blocks.push(id); }
      }
      if (accept.tags !== undefined) {
        if (!Array.isArray(accept.tags)) fail(`parts.${char}.accept.tags 必须是数组`);
        for (const tag of accept.tags) { if (!this.blockTags.has(tag)) fail(`parts.${char}.accept 引用了未知方块标签: ${tag}`); n.tags.push(tag); }
      }
      if (!n.blocks.length && !n.tags.length && !n.anySolid) fail(`parts.${char}.accept 至少要给出 blocks、tags 或 anySolid`);
      if (role === 'air') {
        if (n.anySolid || n.tags.length || n.blocks.length !== 1 || n.blocks[0] !== 'air') fail(`parts.${char} 的 air 角色必须且只能接受 blocks:['air']`);
      } else if (n.blocks.includes('air') || n.tags.includes('air')) {
        fail(`parts.${char} 的非 air 角色不能接受 air`);
      }
      return n;
    }
    _matchesBlock(blockId, accept) {
      if (blockId === null || blockId === undefined) return false;
      const block = this.blocks.get(blockId);
      if (!block) return false;
      if (accept.blocks.includes(blockId)) return true;
      if (accept.anySolid && block.solid) return true;
      return accept.tags.some((tag) => block.tags.includes(tag));
    }
    /**
     * 注册并规范化一个多方块结构：
     * - 校验 pattern 是规则长方体、所有字符都有 parts 定义、方块/标签引用存在；
     * - 恰好一个 controller；air 只能是空气；可设置 minimums（角色下限）与 minBlockCounts（具体方块下限）；
     * - 结构方块下限只统计 role === 'structure' 的格，不把输入/输出/能源舱口计入。
     * 成功后存入 this.multiblocks，返回规范化定义。
     */
    registerMultiblock(def) {
      if (!isObj(def)) fail('多方块定义必须是对象');
      if (typeof def.id !== 'string' || !ID_RE.test(def.id)) fail(`多方块 id 非法: ${def.id}`);
      if (this.multiblocks.has(def.id)) fail(`多方块 id 重复: ${def.id}`);
      if (typeof def.name !== 'string' || !def.name.trim()) fail(`多方块 ${def.id} 缺少名称`);
      const layers = def.pattern && def.pattern.layers;
      if (!Array.isArray(layers) || layers.length === 0) fail(`多方块 ${def.id}: pattern.layers 必须是非空数组（从下到上）`);
      if (layers.length > 64) fail(`多方块 ${def.id}: 高度过大`);
      let width = null, depth = null;
      for (let z = 0; z < layers.length; z++) {
        const layer = layers[z];
        if (!Array.isArray(layer) || layer.length === 0) fail(`多方块 ${def.id}: 第 ${z} 层必须是非空行数组`);
        if (depth === null) depth = layer.length; else if (layer.length !== depth) fail(`多方块 ${def.id}: 第 ${z} 层深度不一致`);
        for (let y = 0; y < layer.length; y++) {
          const row = layer[y];
          if (typeof row !== 'string' || row.length === 0) fail(`多方块 ${def.id}: 第 ${z} 层第 ${y} 行必须是非空字符串`);
          if (width === null) width = row.length; else if (row.length !== width) fail(`多方块 ${def.id}: 第 ${z} 层第 ${y} 行宽度不一致`);
          if (width > 64 || depth > 64) fail(`多方块 ${def.id}: 尺寸过大`);
          for (const ch of row) if (ch === ' ' || ch === '\t') fail(`多方块 ${def.id}: 空格不是合法模式字符，请用显式字符表示空气`);
        }
      }
      if (!isObj(def.parts)) fail(`多方块 ${def.id}: parts 必须是字符映射对象`);
      const normalizedParts = {};
      for (const [ch, part] of Object.entries(def.parts)) {
        if ([...ch].length !== 1) fail(`多方块 ${def.id}: parts 的 key 必须是单个字符: ${ch}`);
        if (!isObj(part)) fail(`多方块 ${def.id}: parts.${ch} 必须是对象`);
        if (!ROLES.includes(part.role)) fail(`多方块 ${def.id}: parts.${ch}.role 非法: ${part.role}`);
        normalizedParts[ch] = {
          label: part.label || ch, role: part.role,
          accept: this._validateAccept(part.accept, ch, part.role)
        };
      }
      const cells = [];
      for (let z = 0; z < layers.length; z++) for (let y = 0; y < layers[z].length; y++) for (let x = 0; x < layers[z][y].length; x++) {
        const ch = layers[z][y][x];
        const part = normalizedParts[ch];
        if (!part) fail(`多方块 ${def.id}: pattern 使用了未在 parts 定义的字符 '${ch}' (${x},${y},${z})`);
        cells.push({ x, y, z, char: ch, role: part.role, label: part.label, accept: part.accept });
      }
      const roleCellCounts = countBy(cells, (c) => c.role);
      const controllers = cells.filter((c) => c.role === 'controller');
      if (controllers.length !== 1) fail(`多方块 ${def.id}: 必须恰好有 1 个 controller 格，实际 ${controllers.length}`);
      const ctrl = controllers[0];
      const controllerPart = normalizedParts[ctrl.char];
      const controllerBlockIds = [...this.blocks.keys()].filter((id) => this._matchesBlock(id, controllerPart.accept));
      if (controllerBlockIds.length === 0) fail(`多方块 ${def.id}: controller 的 accept 没有匹配任何方块`);
      if (def.controllerBlock !== undefined && !controllerBlockIds.includes(def.controllerBlock)) fail(`多方块 ${def.id}: controllerBlock 不在 controller accept 中`);
      // minimums: 角色格数下限；structure 的计数完全排除 controller / 功能舱口 / air / wildcard。
      const minimums = {};
      if (def.minimums !== undefined && !isObj(def.minimums)) fail(`多方块 ${def.id}: minimums 必须是对象`);
      for (const [role, raw] of Object.entries(def.minimums || {})) {
        if (!ROLES.includes(role)) fail(`多方块 ${def.id}: minimums 含未知角色: ${role}`);
        if (!Number.isInteger(raw) || raw < 0) fail(`多方块 ${def.id}: minimums.${role} 必须是非负整数`);
        const available = roleCellCounts[role] || 0;
        if (raw > available) fail(`多方块 ${def.id}: minimums.${role}=${raw} 超过模式中该角色的格数 ${available}`);
        minimums[role] = raw;
      }
      const minBlockCounts = {};
      if (def.minBlockCounts !== undefined && !isObj(def.minBlockCounts)) fail(`多方块 ${def.id}: minBlockCounts 必须是对象`);
      for (const [bid, raw] of Object.entries(def.minBlockCounts || {})) {
        if (!this.blocks.has(bid)) fail(`多方块 ${def.id}: minBlockCounts 含未知方块: ${bid}`);
        if (!Number.isInteger(raw) || raw < 0) fail(`多方块 ${def.id}: minBlockCounts.${bid} 必须是非负整数`);
        const possible = cells.filter((c) => this._matchesBlock(bid, c.accept)).length;
        if (raw > possible) fail(`多方块 ${def.id}: minBlockCounts.${bid}=${raw} 超过可接受该方块的格数 ${possible}`);
        minBlockCounts[bid] = raw;
      }
      const normalized = {
        ...def,
        pattern: { layers: layers.map((l) => l.slice()) },
        parts: normalizedParts,
        dimensions: { width, depth, height: layers.length },
        controller: { x: ctrl.x, y: ctrl.y, z: ctrl.z },
        controllerChar: ctrl.char,
        controllerBlockIds,
        facings: def.rotatable === false ? [0] : [0, 1, 2, 3],
        rotatable: def.rotatable !== false,
        minimums,
        minBlockCounts,
        cells,
        roleCellCounts,
        cellsByRole: countBy(cells, (c) => c.role),
        functionalRoles: Object.keys(roleCellCounts).filter((r) => !['structure', 'air', 'controller'].includes(r)),
        controllerCount: 1
      };
      this.multiblocks.set(normalized.id, normalized);
      return normalized;
    }
    getMultiblock(id) { return this.multiblocks.get(id) || null; }

    /** 在某个控制器位置检查某结构是否成形。facing：0..3 为四个90°朝向。 */
    checkMultiblock(world, defOrId, controllerPos, facing) {
      const def = typeof defOrId === 'string' ? this.getMultiblock(defOrId) : defOrId;
      if (!def) fail(`未知多方块: ${defOrId}`);
      const ctrl = posObj(controllerPos, 'controllerPos');
      const face = ((Math.floor(facing || 0) % 4) + 4) % 4;
      const failures = [];
      if (!def.facings.includes(face)) failures.push({ kind: 'facing-not-allowed', facing: face });
      const ctrlBlock = world.getBlock(ctrl.x, ctrl.y, ctrl.z);
      if (!def.controllerBlockIds.includes(ctrlBlock)) failures.push({ kind: 'controller-block', expected: def.controllerBlockIds, actual: ctrlBlock });
      const countsByRole = {};
      const countsByBlock = {};
      for (const cell of def.cells) {
        const [rx, ry] = rotate(cell.x - def.controller.x, cell.y - def.controller.y, face);
        const wx = ctrl.x + rx, wy = ctrl.y + ry, wz = ctrl.z + (cell.z - def.controller.z);
        const actual = world.getBlock(wx, wy, wz);
        const ok = this._matchesBlock(actual, cell.accept);
        if (!ok) {
          failures.push({ kind: 'block-mismatch', x: wx, y: wy, z: wz, expected: cell.role, actual });
          continue;
        }
        countsByRole[cell.role] = (countsByRole[cell.role] || 0) + 1;
        countsByBlock[actual] = (countsByBlock[actual] || 0) + 1;
      }
      for (const [role, minimum] of Object.entries(def.minimums)) {
        const actual = countsByRole[role] || 0;
        if (actual < minimum) failures.push({ kind: 'role-minimum', role, required: minimum, actual });
      }
      for (const [bid, minimum] of Object.entries(def.minBlockCounts)) {
        const actual = countsByBlock[bid] || 0;
        if (actual < minimum) failures.push({ kind: 'block-minimum', block: bid, required: minimum, actual });
      }
      return {
        ok: failures.length === 0, definitionId: def.id, name: def.name, facing: face,
        controllerPos: ctrl, counts: countsByRole, blockCounts: countsByBlock,
        structureCount: countsByRole.structure || 0, functionalCount: countsByRole,
        matchedCells: Object.values(countsByRole).reduce((a, b) => a + b, 0), failures
      };
    }

    /** 扫描世界内所有注册结构的控制器候选；返回去重后的成形结构（同结构同控制器取最小facing）。 */
    scanMultiblocks(world) {
      const found = [];
      const seen = new Set();
      for (const def of this.multiblocks.values()) {
        const controllerSet = new Set(def.controllerBlockIds);
        for (let z = 0; z < world.height; z++) for (let y = 0; y < world.depth; y++) for (let x = 0; x < world.width; x++) {
          if (!controllerSet.has(world.getBlock(x, y, z))) continue;
          for (const facing of def.facings) {
            const result = this.checkMultiblock(world, def, { x, y, z }, facing);
            if (!result.ok) continue;
            const key = def.id + '@' + x + ',' + y + ',' + z;
            if (seen.has(key)) continue;
            seen.add(key);
            found.push({ ...result, key });
            break;
          }
        }
      }
      return found;
    }

    /** 开发/测试辅助：按结构模式放置（structure 默认 stone，其它取 accept 的第一个方块；可 override 按字符指定）。 */
    stampMultiblock(world, defOrId, controllerPos, facing, options) {
      const def = typeof defOrId === 'string' ? this.getMultiblock(defOrId) : defOrId;
      if (!def) fail(`未知多方块: ${defOrId}`);
      const ctrl = posObj(controllerPos, 'controllerPos');
      const face = ((Math.floor(facing || 0) % 4) + 4) % 4;
      const opt = options || {};
      const overrides = opt.byChar || {};
      for (const cell of def.cells) {
        const [rx, ry] = rotate(cell.x - def.controller.x, cell.y - def.controller.y, face);
        const wx = ctrl.x + rx, wy = ctrl.y + ry, wz = ctrl.z + (cell.z - def.controller.z);
        let block = overrides[cell.char];
        if (!block) {
          if (cell.role === 'air') block = 'air';
          else if (cell.role === 'structure' && opt.structureBlock) block = opt.structureBlock;
          else if (cell.accept.blocks.length) block = cell.accept.blocks[0];
          else if (cell.accept.tags.length) {
            const id = this.blockLibrary.byTag(cell.accept.tags[0]).find((bid) => this._matchesBlock(bid, cell.accept));
            block = id || null;
          } else {
            block = this.blockList.find((b) => b.solid && this._matchesBlock(b.id, cell.accept));
          }
        }
        if (!block) fail(`无法为字符 ${cell.char} 选择方块`);
        world.setBlock(wx, wy, wz, block);
      }
      return this.checkMultiblock(world, def, ctrl, face);
    }

    listItems() { return [...this.items.values()]; }
    listRecipes() { return [...this.recipes.values()]; }
    listMultiblocks() { return [...this.multiblocks.values()]; }
    summary() { return { blocks: this.blockList.length, items: this.items.size, recipes: this.recipes.size, multiblocks: this.multiblocks.size }; }
    snapshot() {
      return { blocks: this.blockList, items: this.listItems(), recipes: this.listRecipes(), multiblocks: this.listMultiblocks() };
    }
  }

  root.GMNH.GameTables = GameTables;
  root.GMNH.ROLE_LABELS = ROLE_LABELS;
  root.GMNH.ROLES = ROLES;
  if (typeof module === 'object' && module.exports) module.exports = GameTables;
})(typeof globalThis !== 'undefined' ? globalThis : this);

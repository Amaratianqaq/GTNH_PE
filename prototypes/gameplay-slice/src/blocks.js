(function (root) {
  'use strict';

  // GMNH 主体方块库（本纵切使用的第一版权威定义）。
  // 方块 ID 同时被地图、物品可放置映射、内容表和多方块注册器引用。
  const BLOCKS = [
    { id: 'air', name: '空气', category: 'air', tags: ['air'], solid: false, transparent: true, glyph: ' ', color: [0, 0, 0], description: '空格，允许角色或结构空腔通过。' },
    { id: 'stone', name: '石头', category: 'natural', tags: ['natural', 'stone', 'structure', 'solid'], solid: true, glyph: '#', color: [157, 176, 188], description: '最基础的岩层与结构外壳材料。' },
    { id: 'cobblestone', name: '圆石', category: 'building', tags: ['building', 'stone', 'structure', 'solid'], solid: true, glyph: '#', color: [132, 149, 158], description: '粗糙的石头结构材料。' },
    { id: 'stone_bricks', name: '石砖', category: 'building', tags: ['building', 'stone', 'structure', 'solid'], solid: true, glyph: '#', color: [166, 177, 180], description: '规整的结构方块。' },
    { id: 'machine_casing', name: '机器外壳', category: 'machine', tags: ['machine', 'structure', 'solid', 'casing'], solid: true, glyph: 'M', color: [117, 128, 126], description: '多方块机器外壳与可替换结构块。' },
    { id: 'dirt', name: '泥土', category: 'natural', tags: ['natural', 'soil', 'solid'], solid: true, glyph: '.', color: [126, 93, 63], description: '未进入首批地图的自然方块。' },
    { id: 'grass_block', name: '草方块', category: 'natural', tags: ['natural', 'soil', 'solid'], solid: true, glyph: '.', color: [103, 166, 108], description: '覆盖草皮的泥土。' },
    { id: 'sand', name: '沙子', category: 'natural', tags: ['natural', 'sand', 'solid'], solid: true, glyph: ':', color: [201, 184, 126], description: '松散沙质方块。' },
    { id: 'gravel', name: '沙砾', category: 'natural', tags: ['natural', 'gravel', 'solid'], solid: true, glyph: ':', color: [154, 147, 137], description: '砾石质方块。' },
    { id: 'clay', name: '黏土', category: 'natural', tags: ['natural', 'clay', 'solid'], solid: true, glyph: ':', color: [154, 166, 175], description: '黏土矿料。' },
    { id: 'oak_log', name: '橡木原木', category: 'natural', tags: ['natural', 'wood', 'solid'], solid: true, glyph: '|', color: [133, 97, 59], description: '原木；熔炉炭化配方输入。' },
    { id: 'oak_planks', name: '橡木木板', category: 'building', tags: ['building', 'wood', 'solid'], solid: true, glyph: '=', color: [176, 139, 84], description: '可制作的结构木板。' },
    { id: 'oak_leaves', name: '橡树树叶', category: 'natural', tags: ['natural', 'leaves', 'solid'], solid: true, glyph: 'T', color: [95, 170, 108], description: '树叶。' },
    { id: 'glass', name: '玻璃', category: 'building', tags: ['building', 'glass', 'solid', 'transparent'], solid: true, glyph: 'O', color: [173, 223, 226], description: '用于机器观察窗的透光结构块。' },
    { id: 'coal_ore', name: '煤矿石', category: 'ore', tags: ['natural', 'ore', 'solid'], solid: true, glyph: 'o', color: [84, 88, 89], description: '煤矿石。' },
    { id: 'copper_ore', name: '铜矿石', category: 'ore', tags: ['natural', 'ore', 'solid'], solid: true, glyph: 'o', color: [207, 124, 83], description: '铜矿石。' },
    { id: 'tin_ore', name: '锡矿石', category: 'ore', tags: ['natural', 'ore', 'solid'], solid: true, glyph: 'o', color: [195, 205, 210], description: '锡矿石。' },
    { id: 'iron_ore', name: '铁矿石', category: 'ore', tags: ['natural', 'ore', 'solid'], solid: true, glyph: 'o', color: [190, 155, 133], description: '铁矿石。' },
    { id: 'water', name: '水', category: 'fluid', tags: ['fluid', 'liquid'], solid: false, transparent: true, glyph: '~', color: [76, 177, 231], description: '液体方块。' },
    { id: 'lava', name: '熔岩', category: 'fluid', tags: ['fluid', 'liquid'], solid: false, transparent: true, glyph: '~', color: [255, 132, 66], description: '高温液体方块。' },
    { id: 'stone_kiln_controller', name: '石窑控制器', category: 'machine', tags: ['machine', 'controller', 'solid'], solid: true, glyph: 'K', color: [232, 183, 96], description: '石窑多方块的核心控制器。' },
    { id: 'hatch_item_input', name: '物品输入舱口', category: 'hatch', tags: ['machine', 'hatch', 'item_input', 'solid'], solid: true, glyph: 'I', color: [220, 172, 78], description: '多方块物品输入功能舱口。' },
    { id: 'hatch_item_output', name: '物品输出舱口', category: 'hatch', tags: ['machine', 'hatch', 'item_output', 'solid'], solid: true, glyph: 'O', color: [224, 167, 79], description: '多方块物品输出功能舱口。' },
    { id: 'hatch_energy_input', name: '能源输入舱口', category: 'hatch', tags: ['machine', 'hatch', 'energy_input', 'solid'], solid: true, glyph: 'E', color: [88, 200, 192], description: '多方块能源输入功能舱口。' },
    { id: 'hatch_energy_output', name: '能源输出舱口', category: 'hatch', tags: ['machine', 'hatch', 'energy_output', 'solid'], solid: true, glyph: 'e', color: [76, 162, 178], description: '多方块能源输出功能舱口。' },
    { id: 'hatch_fluid_input', name: '流体输入舱口', category: 'hatch', tags: ['machine', 'hatch', 'fluid_input', 'solid'], solid: true, glyph: 'F', color: [80, 166, 225], description: '多方块流体输入功能舱口。' },
    { id: 'hatch_fluid_output', name: '流体输出舱口', category: 'hatch', tags: ['machine', 'hatch', 'fluid_output', 'solid'], solid: true, glyph: 'f', color: [65, 143, 209], description: '多方块流体输出功能舱口。' },
    { id: 'hatch_muffler', name: '消音舱口', category: 'hatch', tags: ['machine', 'hatch', 'muffler', 'solid'], solid: true, glyph: 'q', color: [143, 156, 158], description: '多方块废气/噪音释放功能舱口。' },
    { id: 'hatch_maintenance', name: '维护舱口', category: 'hatch', tags: ['machine', 'hatch', 'maintenance', 'solid'], solid: true, glyph: 'W', color: [160, 174, 178], description: '多方块维护功能舱口。' }
  ];

  const all = BLOCKS.map((b) => Object.freeze({ ...b, tags: Object.freeze(b.tags.slice()), color: Object.freeze(b.color.slice()) }));
  const byId = new Map(all.map((b) => [b.id, b]));
  const tagsIndex = new Map();
  for (const b of all) for (const t of b.tags) {
    if (!tagsIndex.has(t)) tagsIndex.set(t, []);
    tagsIndex.get(t).push(b.id);
  }
  const aliases = {
    stone: ['岩石', '石', 'rock'], cobblestone: ['圆石', 'cobble'], stone_bricks: ['石砖', 'bricks'],
    machine_casing: ['外壳', '机壳', 'casing'], stone_kiln_controller: ['控制器', 'controller', '石窑'],
    hatch_item_input: ['输入舱', '物品输入', 'item input'], hatch_item_output: ['输出舱', '物品输出', 'item output'],
    hatch_energy_input: ['能源输入', '能量输入', 'energy input'], hatch_energy_output: ['能源输出', '能量输出', 'energy output'],
    hatch_fluid_input: ['流体输入', 'fluid input'], hatch_fluid_output: ['流体输出', 'fluid output'],
    hatch_muffler: ['消音', 'muffler'], hatch_maintenance: ['维护', 'maintenance']
  };
  function norm(s) { return String(s == null ? '' : s).trim().toLowerCase(); }
  function tagsOf(id) { return byId.has(id) ? byId.get(id).tags : []; }

  /**
   * 搜索方块库：支持 id、中英文名、类别、标签和别名。
   * 多个词用空格分隔，全部命中才算；limit 默认 30。
   */
  function search(query, options) {
    const opt = options || {};
    const tokens = norm(query).split(/\s+/).filter(Boolean);
    const wantCategory = opt.category ? norm(opt.category) : '';
    const wantTag = opt.tag ? norm(opt.tag) : '';
    const limit = Math.max(1, Math.min(200, Number(opt.limit) || 30));
    let rows = all.slice();
    if (opt.excludeAir) rows = rows.filter((b) => b.id !== 'air');
    if (wantCategory) rows = rows.filter((b) => norm(b.category) === wantCategory);
    if (wantTag) rows = rows.filter((b) => b.tags.map(norm).includes(wantTag));
    const scored = [];
    for (const b of rows) {
      const hay = norm([b.id, b.name, b.category, b.tags.join(' '), (aliases[b.id] || []).join(' ')].join(' '));
      if (!tokens.every((t) => hay.includes(t))) continue;
      let score = 0;
      if (tokens.length && tokens.every((t) => norm(b.id) === t || norm(b.name) === t)) score += 100;
      else if (tokens.length && tokens.every((t) => norm(b.id).startsWith(t) || norm(b.name).startsWith(t))) score += 50;
      if (tokens.length && tokens.every((t) => norm(b.id).includes(t))) score += 10;
      scored.push({ block: b, score });
    }
    scored.sort((a, b) => b.score - a.score || a.block.id.localeCompare(b.block.id));
    return scored.slice(0, limit).map((x) => x.block);
  }

  const BlockLibrary = Object.freeze({
    all, byId, tagsIndex, search, tagsOf,
    get(id) { return byId.get(id) || null; },
    has(id) { return byId.has(id); },
    byTag(tag) { return (tagsIndex.get(tag) || []).slice(); }
  });
  root.GMNH = root.GMNH || {};
  root.GMNH.BlockLibrary = BlockLibrary;
  if (typeof module === 'object' && module.exports) module.exports = BlockLibrary;
})(typeof globalThis !== 'undefined' ? globalThis : this);

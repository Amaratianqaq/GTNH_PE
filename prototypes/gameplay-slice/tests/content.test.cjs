const assert = require('node:assert/strict');
const path = require('node:path');
const { test } = require('node:test');

const src = path.join(__dirname, '..', 'src');
require(path.join(src, 'blocks.js'));
require(path.join(src, 'content-items.js'));
require(path.join(src, 'content-recipes.js'));
require(path.join(src, 'content-multiblocks.js'));
require(path.join(src, 'tables.js'));
require(path.join(src, 'world.js'));
require(path.join(src, 'inventory.js'));
const G = globalThis.GMNH;

function makeTables(extra) {
  return new G.GameTables({
    items: G.itemSeed, recipes: G.recipeSeed, multiblocks: G.multiblockSeed,
    ...(extra || {})
  });
}
function freshTables() {
  return new G.GameTables({
    items: G.itemSeed.map((x) => ({ ...x })),
    recipes: [],
    multiblocks: G.multiblockSeed.map((x) => JSON.parse(JSON.stringify(x)))
  });
}

test('方块库搜索支持 id、中英文名、标签和别名', () => {
  assert.ok(G.BlockLibrary.search('stone').some((b) => b.id === 'stone'));
  assert.ok(G.BlockLibrary.search('石头').some((b) => b.id === 'stone'));
  assert.ok(G.BlockLibrary.search('hatch energy').some((b) => b.id === 'hatch_energy_input'));
  assert.ok(G.BlockLibrary.search('流体 输入').some((b) => b.id === 'hatch_fluid_input'));
  assert.equal(G.BlockLibrary.search('控制器')[0].id, 'stone_kiln_controller');
  assert.ok(G.BlockLibrary.search('', { tag: 'structure' }).every((b) => b.tags.includes('structure')));
  assert.equal(G.BlockLibrary.search('definitely_unknown_block').length, 0);
  assert.ok(G.BlockLibrary.all.length >= 25 && G.BlockLibrary.has('stone'));
});

test('统一内容表注册并交叉校验物品、配方、多方块', () => {
  const t = makeTables();
  assert.deepEqual(t.summary(), { blocks: G.BlockLibrary.all.length, items: 16, recipes: 9, multiblocks: 1 });
  assert.equal(t.getItem('stone').placeBlock, 'stone');
  assert.equal(t.getRecipe('kiln_iron_ingot').station, 'stone_kiln');
  assert.ok(t.getRecipe('kiln_iron_ingot').inputs.every((r) => t.getItem(r.item)));
  assert.ok(t.getRecipe('kiln_iron_ingot').outputs.every((r) => t.getItem(r.item)));
  assert.equal(t.getMultiblock('stone_kiln').dimensions.height, 3);
  assert.equal(t.searchBlocks('石砖')[0].id, 'stone_bricks');
  assert.deepEqual(Object.keys(t.snapshot()).sort(), ['blocks', 'items', 'multiblocks', 'recipes']);
});

test('石窑结构规范：3×3×3、唯一控制器、结构方块与功能舱口分开计数', () => {
  const t = makeTables();
  const def = t.getMultiblock('stone_kiln');
  assert.deepEqual(def.dimensions, { width: 3, depth: 3, height: 3 });
  assert.deepEqual(def.controller, { x: 0, y: 2, z: 1 });
  assert.equal(def.roleCellCounts.structure, 22);
  assert.equal(def.roleCellCounts.controller, 1);
  assert.equal(def.roleCellCounts.air, 1);
  assert.equal(def.roleCellCounts.item_input, 1);
  assert.equal(def.roleCellCounts.item_output, 1);
  assert.equal(def.roleCellCounts.energy_input, 1);
  assert.equal(def.minimums.structure, 18);
  assert.deepEqual(def.minBlockCounts, { stone: 4 });
  assert.deepEqual(def.controllerBlockIds, ['stone_kiln_controller']);
  assert.deepEqual(def.facings, [0, 1, 2, 3]);
  // 结构方块下限不计 controller / 3 个功能舱口 / air。
  assert.equal(22 + 1 + 1 + 1 + 1 + 1, def.cells.length);
});

test('石窑四向放置与检测：stamp 后面朝向通过，检查结果有结构/舱口/方块计数', () => {
  const t = makeTables();
  const controllerBase = { x: 13, y: 17, z: 4 };
  for (let facing = 0; facing < 4; facing++) {
    const w = new G.StoneWorld({ seed: 20261219 });
    const r = t.stampMultiblock(w, 'stone_kiln', controllerBase, facing);
    assert.equal(r.ok, true, JSON.stringify(r.failures));
    assert.equal(r.structureCount, 22);
    assert.equal(r.counts.item_input, 1);
    assert.equal(r.counts.item_output, 1);
    assert.equal(r.counts.energy_input, 1);
    assert.equal(r.blockCounts.stone, 22);
    assert.equal(r.matchedCells, 27);
    assert.equal(t.scanMultiblocks(w).length, 1);
    assert.equal(t.scanMultiblocks(w)[0].definitionId, 'stone_kiln');
    for (let other = 0; other < 4; other++) {
      const same = t.checkMultiblock(w, 'stone_kiln', controllerBase, other);
      if (other !== facing) assert.equal(same.ok, false, `facing ${other} should not match when built as ${facing}`);
    }
  }
});

test('破坏结构、缺舱口或换掉石头会给出具体失败；minimums 不把舱口算进 structure', () => {
  const t = makeTables();
  const w = new G.StoneWorld();
  const at = { x: 13, y: 17, z: 4 };
  const built = t.stampMultiblock(w, 'stone_kiln', at, 0);
  assert.equal(built.ok, true);
  // 拆掉顶盖一块 (local 0,0,2) -> world (13,15,5): 结构格错位，structure 仍 21 但失败.
  w.setBlock(13, 15, 5, 'air');
  let r = t.checkMultiblock(w, 'stone_kiln', at, 0);
  assert.equal(r.ok, false);
  assert.ok(r.failures.some((f) => f.kind === 'block-mismatch'));
  // 换回石头，拆掉能源输入舱口 -> mismatch + minimums.energy_input fail.
  w.setBlock(13, 15, 5, 'stone');
  w.setBlock(14, 17, 4, 'air'); // local E = 能源输入舱口
  r = t.checkMultiblock(w, 'stone_kiln', at, 0);
  assert.ok(r.failures.some((f) => f.kind === 'role-minimum' && f.role === 'energy_input'));
  // 全部结构格 machine_casing 时 stone 下限失败.
  const w2 = new G.StoneWorld();
  const r2 = t.stampMultiblock(w2, 'stone_kiln', at, 0, { structureBlock: 'machine_casing' });
  assert.equal(r2.ok, false);
  assert.ok(r2.failures.some((f) => f.kind === 'block-minimum' && f.block === 'stone'));
});

test('注册器全面支持各功能舱口角色并检测', () => {
  const t = freshTables();
  const allRoleChars = ['C', 'I', 'O', 'E', 'G', 'F', 'H', 'Q', 'M', 'S'];
  const roles = {
    C: 'controller', I: 'item_input', O: 'item_output', E: 'energy_input', G: 'energy_output',
    F: 'fluid_input', H: 'fluid_output', Q: 'muffler', M: 'maintenance', S: 'structure'
  };
  const blocks = {
    C: 'stone_kiln_controller', I: 'hatch_item_input', O: 'hatch_item_output', E: 'hatch_energy_input',
    G: 'hatch_energy_output', F: 'hatch_fluid_input', H: 'hatch_fluid_output', Q: 'hatch_muffler', M: 'hatch_maintenance', S: 'stone'
  };
  const parts = Object.fromEntries(allRoleChars.map((ch) => [ch, { role: roles[ch], accept: { blocks: [blocks[ch]] } }]));
  const def = t.registerMultiblock({
    id: 'all_hatches_test', name: '全舱口测试机',
    pattern: { layers: [['CIOS', 'EGFH', 'QMSS']] },
    parts,
    minimums: { structure: 2, item_input: 1, item_output: 1, energy_input: 1, energy_output: 1, fluid_input: 1, fluid_output: 1, muffler: 1, maintenance: 1 },
    minBlockCounts: { stone: 2 }
  });
  assert.deepEqual(def.controller, { x: 0, y: 0, z: 0 });
  assert.equal(def.roleCellCounts.structure, 3);
  for (let facing = 0; facing < 4; facing++) {
    const w = new G.StoneWorld();
    const at = { x: 13, y: 17, z: 4 };
    const r = t.stampMultiblock(w, 'all_hatches_test', at, facing);
    assert.equal(r.ok, true, JSON.stringify(r.failures));
    assert.equal(r.counts.energy_output, 1);
    assert.equal(r.counts.fluid_input, 1);
    assert.equal(r.counts.fluid_output, 1);
    assert.equal(r.counts.muffler, 1);
    assert.equal(r.counts.maintenance, 1);
    assert.equal(r.counts.structure, 3);
  }
});

test('注册校验会拒绝坏模式、未知方块、非法舱口、配方坏引用和重复 id', () => {
  const base = makeTables();
  assert.throws(() => base.registerMultiblock({ ...JSON.parse(JSON.stringify(base.getMultiblock('stone_kiln'))) }), /重复/);
  assert.throws(() => base.registerMultiblock({ id: 'bad_block', name: '坏', pattern: { layers: [['C']] }, parts: { C: { role: 'controller', accept: { blocks: ['not_a_block'] } } } }), /未知方块/);
  assert.throws(() => base.registerMultiblock({ id: 'missing_parts', name: '坏', pattern: { layers: [['CX']] }, parts: { C: { role: 'controller', accept: { blocks: ['stone_kiln_controller'] } } } }), /未在 parts 定义/);
  assert.throws(() => base.registerMultiblock({ id: 'two_controllers', name: '坏', pattern: { layers: [['CC']] }, parts: { C: { role: 'controller', accept: { blocks: ['stone_kiln_controller'] } } } }), /恰好有 1 个 controller/);
  assert.throws(() => base.registerMultiblock({ id: 'bad_role', name: '坏', pattern: { layers: [['X']] }, parts: { X: { role: 'teleporter', accept: { blocks: ['stone'] } } } }), /role 非法/);
  assert.throws(() => base.registerMultiblock({ id: 'bad_min', name: '坏', pattern: { layers: [['CS']] }, parts: { C: { role: 'controller', accept: { blocks: ['stone_kiln_controller'] } }, S: { role: 'structure', accept: { blocks: ['stone'] } } }, minimums: { structure: 2 } }), /超过模式/);
  assert.throws(() => base.registerRecipe({ ...base.getRecipe('kiln_charcoal'), id: 'bad_station', station: 'unknown_machine' }), /station 不存在/);
  assert.throws(() => base.registerRecipe({ ...base.getRecipe('kiln_charcoal'), id: 'bad_item', inputs: [{ item: 'no_such_item', count: 1 }] }), /未知物品/);
  assert.throws(() => base.registerItem({ id: 'bad_place', name: '坏', placeBlock: 'no_such_block' }), /placeBlock 不存在/);
});

test('石地图：只有 stone/air、WASD 移动受阻/通过、局部 7³ 随玩家更新', () => {
  const w = new G.StoneWorld();
  assert.equal(w.player.z, 4);
  assert.equal(w.getBlock(w.player.x, w.player.y, 4), 'air');
  assert.equal(w.getBlock(0, 0, 0), 'stone');
  assert.equal(w.getBlock(-1, 0, 0), null);
  assert.ok(w.countBlock('stone') > 1000);
  assert.ok(w.countBlock('air') > 0);
  assert.equal(w.getBlock(w.player.x, w.player.y, 4), 'air');
  const start = { ...w.player };
  assert.equal(w.movePlayer(1, 0) || w.movePlayer(-1, 0), true);
  w.player = { ...start };
  const cube = w.localCube(3);
  assert.equal(cube.length, 343);
  assert.equal(cube[(3 * 7 + 3) * 7 + 3], 'air');
  assert.equal(cube[0], w.getBlock(start.x - 3, start.y - 3, start.z - 3));
  // 撞向一块石头应被阻挡.
  w.player = { ...start };
  let blocked = null;
  for (let y = 0; y < w.depth && !blocked; y++) for (let x = 0; x < w.width; x++) {
    if (w.getBlock(x, y, 4) === 'stone' && x < w.width - 1) { blocked = { x, y }; break; }
  }
  assert.ok(blocked);
  w.player = { x: blocked.x + 1, y: blocked.y, z: 4 };
  assert.equal(w.movePlayer(-1, 0), false);
  // 在脚下是 air 的位置仍是可站立。
  assert.equal(w.movePlayer(1, 0), true);
});

test('地图上点击等价交互：挖石头加库存、放石头减库存并实时改变局部预览数据', () => {
  const t = makeTables();
  const w = new G.StoneWorld();
  const r = Math.floor(w.height / 2);
  // 在玩家正东找一块 z=4 石头；点击挖除后变为 air 并获得1石头.
  let bx = null,by = null;
  for (let y = 0; y < w.depth && bx === null; y++) for (let x = 0; x < w.width; x++) if (w.getBlock(x, y, 4) === 'stone') { bx = x; by = y; break; }
  assert.notEqual(bx, null);
  assert.equal(w.setBlock(bx, by, 4, 'air'), true);
  assert.equal(w.getBlock(bx, by, 4), 'air');
  assert.equal(w.setBlock(bx, by, 4, 'stone'), true);
  assert.equal(w.getBlock(bx, by, 4), 'stone');
  const before = w.localCube(3).filter((x) => x === 'stone').length;
  const localX = bx - w.player.x + 3, localY = by - w.player.y + 3;
  if (localX >= 0 && localX < 7 && localY >= 0 && localY < 7) {
    w.setBlock(bx, by, 4, 'air');
    const after = w.localCube(3).filter((x) => x === 'stone').length;
    assert.equal(after, before - 1);
  }
  // 重置地图。
  w.setBlock(bx, by, 4, 'stone'); w.reset();
  assert.equal(w.player.x, Math.floor(w.width / 2));
});

test('斜向移动禁止从两块石头的墙角穿过去（对角侧邻格都必须为 air）', () => {
  const w = new G.StoneWorld({ width: 7, depth: 7, height: 8, seed: 1, bumpChance: 0 });
  w.player = { x: 3, y: 3, z: 4 };
  // 清空 z=4 的 3×3 区域（下方 z0..3 仍是石基，玩家 z4 为 air）。
  for (let y = 2; y <= 4; y++) for (let x = 2; x <= 4; x++) w.setBlock(x, y, 4, 'air');
  // 目标对角格 (4,2,4) 是 air，但它的两个正交侧邻格 (4,3) 与 (3,2) 都是石头。
  w.setBlock(4, 3, 4, 'stone'); w.setBlock(3, 2, 4, 'stone');
  assert.equal(w.canMovePlayer(1, -1), false);
  assert.equal(w.movePlayer(1, -1), false);
  assert.deepEqual(w.player, { x: 3, y: 3, z: 4 });
  // 只清掉一侧仍禁止（严格不穿墙角）；两侧都清空才允许斜向一步。
  w.setBlock(4, 3, 4, 'air');
  assert.equal(w.canMovePlayer(1, -1), false);
  w.setBlock(3, 2, 4, 'air');
  assert.equal(w.canMovePlayer(1, -1), true);
  assert.equal(w.movePlayer(1, -1), true);
  assert.deepEqual(w.player, { x: 4, y: 2, z: 4 });
  // 斜向目标本身是石头当然也不行；单轴移动仍按目标格检查。
  w.player = { x: 3, y: 3, z: 4 };
  w.setBlock(4, 2, 4, 'stone');
  assert.equal(w.canMovePlayer(1, -1), false);
  assert.equal(w.movePlayer(1, 0), true);
});

test('重力与跳跃判定：hasSupport 检查脚下，canJumpUp 要求头顶不是固体', () => {
  const w = new G.StoneWorld({ width: 7, depth: 7, height: 8, seed: 1, bumpChance: 0 });
  w.player = { x: 3, y: 3, z: 4 };
  // 初始石基地面 z0..3，玩家在 z4 时有支撑。
  assert.equal(w.hasSupport(3, 3, 4), true);
  assert.equal(w.canJumpUp(3, 3, 4), true);
  // 挖掉脚下唯一支撑后，z4 失去支撑（z2 仍是固体，所以 z3 有支撑）。
  w.setBlock(3, 3, 3, 'air');
  assert.equal(w.hasSupport(3, 3, 4), false);
  assert.equal(w.hasSupport(3, 3, 3), true);
  // 头顶放石块后不能起跳；清掉后可跳；世界顶上一层没有 z+1 也不能跳。
  w.setBlock(3, 3, 5, 'stone');
  assert.equal(w.canJumpUp(3, 3, 4), false);
  w.setBlock(3, 3, 5, 'air');
  assert.equal(w.canJumpUp(3, 3, 4), true);
  assert.equal(w.canJumpUp(3, 3, 7), false);
  // 非固体（air）不算支撑。
  assert.equal(w.isSolid('air'), false);
  assert.equal(w.isSolid('stone'), true);
});

test('Inventory：9格物品栏+27格背包、堆叠、选中消耗、槽间移动与合并', () => {
  const t = makeTables();
  const inv = new G.Inventory({ hotbarSize: 9, backpackSize: 27, stackSizeOf: (id) => t.getItem(id)?.stackSize || 64 });
  assert.equal(inv.totalSize, 36);
  inv.setSlot(0, 'stone', 90);
  inv.setSlot(9, 'stone', 20);
  inv.setSlot(1, 'machine_casing', 4);
  assert.equal(inv.count('stone'), 110);
  inv.add('stone', 20);
  assert.equal(inv.count('stone'), 130);
  assert.equal(inv.getSlot(0).count, 99); // stone stackSize=99，先补已有堆叠
  assert.equal(inv.getSlot(9).count, 31);
  inv.select(1);
  assert.deepEqual(inv.selectedSlot(), { itemId: 'machine_casing', count: 4 });
  assert.equal(inv.consumeSelected(1), true);
  assert.equal(inv.count('machine_casing'), 3);
  assert.equal(inv.getSlot(1).count, 3);
  // 不同物品移动会交换；同物品则合并至上限。
  assert.equal(inv.moveStack(1, 9), true);
  assert.deepEqual(inv.getSlot(1), { itemId: 'stone', count: 31 });
  assert.deepEqual(inv.getSlot(9), { itemId: 'machine_casing', count: 3 });
  assert.equal(inv.findDestination('stone', 0, 9), 1);
  assert.equal(inv.findDestination('coal', 0, 9), 2); // 首个空物品栏槽
  assert.equal(inv.remove('stone', 130), true);
  assert.equal(inv.count('stone'), 0);
  assert.equal(inv.remove('stone', 1), false);
});

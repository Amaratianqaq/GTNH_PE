(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};
  // 配方表种子。station 取 hand / crafting_table / 已注册多方块 id。
  root.GMNH.recipeSeed = [
    { id: 'craft_stone_bricks', name: '压制石砖', category: 'crafting', station: 'crafting_table', durationTicks: 20,
      inputs: [{ item: 'stone', count: 4 }], outputs: [{ item: 'stone_bricks', count: 2 }], energyPerTick: 0 },
    { id: 'craft_machine_casing', name: '机器外壳', category: 'crafting', station: 'crafting_table', durationTicks: 40,
      inputs: [{ item: 'stone_bricks', count: 4 }, { item: 'iron_ingot', count: 2 }], outputs: [{ item: 'machine_casing', count: 1 }], energyPerTick: 0 },
    { id: 'craft_stone_kiln_controller', name: '石窑控制器', category: 'crafting', station: 'crafting_table', durationTicks: 60,
      inputs: [{ item: 'machine_casing', count: 4 }, { item: 'stone_bricks', count: 4 }, { item: 'glass', count: 2 }], outputs: [{ item: 'stone_kiln_controller', count: 1 }], energyPerTick: 0 },
    { id: 'craft_hatch_item_input', name: '物品输入舱口', category: 'crafting', station: 'crafting_table', durationTicks: 30,
      inputs: [{ item: 'machine_casing', count: 1 }, { item: 'stone_bricks', count: 2 }], outputs: [{ item: 'hatch_item_input', count: 1 }], energyPerTick: 0 },
    { id: 'craft_hatch_item_output', name: '物品输出舱口', category: 'crafting', station: 'crafting_table', durationTicks: 30,
      inputs: [{ item: 'machine_casing', count: 1 }, { item: 'stone_bricks', count: 2 }], outputs: [{ item: 'hatch_item_output', count: 1 }], energyPerTick: 0 },
    { id: 'craft_hatch_energy_input', name: '能源输入舱口', category: 'crafting', station: 'crafting_table', durationTicks: 30,
      inputs: [{ item: 'machine_casing', count: 1 }, { item: 'glass', count: 2 }], outputs: [{ item: 'hatch_energy_input', count: 1 }], energyPerTick: 0 },
    { id: 'kiln_iron_ingot', name: '石窑炼铁', category: 'smelting', station: 'stone_kiln', durationTicks: 200,
      inputs: [{ item: 'iron_ore', count: 2 }, { item: 'coal', count: 1 }], outputs: [{ item: 'iron_ingot', count: 2 }], energyPerTick: 16 },
    { id: 'kiln_copper_ingot', name: '石窑炼铜', category: 'smelting', station: 'stone_kiln', durationTicks: 180,
      inputs: [{ item: 'copper_ore', count: 2 }, { item: 'coal', count: 1 }], outputs: [{ item: 'copper_ingot', count: 2 }], energyPerTick: 16 },
    { id: 'kiln_charcoal', name: '石窑烧炭', category: 'smelting', station: 'stone_kiln', durationTicks: 120,
      inputs: [{ item: 'oak_log', count: 1 }], outputs: [{ item: 'charcoal', count: 1 }], energyPerTick: 8 }
  ];
})(typeof globalThis !== 'undefined' ? globalThis : this);

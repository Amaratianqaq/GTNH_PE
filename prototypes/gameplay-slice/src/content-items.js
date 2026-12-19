(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};
  // 物品表种子。placeBlock 可选，指回方块库；配方通过 item id 引用。
  root.GMNH.itemSeed = [
    { id: 'stone', name: '石头', category: 'material', stackSize: 99, glyph: '#', color: [157, 176, 188], placeBlock: 'stone', description: '基础岩料；地图中可直接挖取。' },
    { id: 'cobblestone', name: '圆石', category: 'material', stackSize: 99, glyph: '#', color: [132, 149, 158], placeBlock: 'cobblestone', description: '粗糙石料。' },
    { id: 'stone_bricks', name: '石砖', category: 'material', stackSize: 99, glyph: '#', color: [166, 177, 180], placeBlock: 'stone_bricks', description: '由石头烧制/压制的规整石料。' },
    { id: 'machine_casing', name: '机器外壳', category: 'component', stackSize: 32, glyph: 'M', color: [117, 128, 126], placeBlock: 'machine_casing', description: '多方块机器的基础结构件。' },
    { id: 'stone_kiln_controller', name: '石窑控制器', category: 'machine', stackSize: 4, glyph: 'K', color: [232, 183, 96], placeBlock: 'stone_kiln_controller', description: '石窑结构锚点。' },
    { id: 'hatch_item_input', name: '物品输入舱口', category: 'hatch', stackSize: 8, glyph: 'I', color: [220, 172, 78], placeBlock: 'hatch_item_input', description: '石窑输入物品的舱口。' },
    { id: 'hatch_item_output', name: '物品输出舱口', category: 'hatch', stackSize: 8, glyph: 'O', color: [224, 167, 79], placeBlock: 'hatch_item_output', description: '石窑输出物品的舱口。' },
    { id: 'hatch_energy_input', name: '能源输入舱口', category: 'hatch', stackSize: 8, glyph: 'E', color: [88, 200, 192], placeBlock: 'hatch_energy_input', description: '石窑供能的舱口。' },
    { id: 'coal', name: '煤', category: 'fuel', stackSize: 64, glyph: 'c', color: [90, 94, 98], description: '燃料。' },
    { id: 'charcoal', name: '木炭', category: 'fuel', stackSize: 64, glyph: 'c', color: [139, 120, 90], description: '石窑炭化产物。' },
    { id: 'oak_log', name: '橡木原木', category: 'material', stackSize: 64, glyph: '|', color: [133, 97, 59], placeBlock: 'oak_log', description: '石窑炭化输入。' },
    { id: 'iron_ore', name: '铁矿石', category: 'ore', stackSize: 64, glyph: 'o', color: [190, 155, 133], placeBlock: 'iron_ore', description: '石窑冶炼输入。' },
    { id: 'iron_ingot', name: '铁锭', category: 'ingot', stackSize: 64, glyph: 'i', color: [203, 211, 216], description: '机器零件原料。' },
    { id: 'copper_ore', name: '铜矿石', category: 'ore', stackSize: 64, glyph: 'o', color: [207, 124, 83], placeBlock: 'copper_ore', description: '石窑冶炼输入。' },
    { id: 'copper_ingot', name: '铜锭', category: 'ingot', stackSize: 64, glyph: 'i', color: [217, 143, 96], description: '金属原料。' },
    { id: 'glass', name: '玻璃', category: 'material', stackSize: 64, glyph: 'O', color: [173, 223, 226], placeBlock: 'glass', description: '透明结构材料。' }
  ];
})(typeof globalThis !== 'undefined' ? globalThis : this);

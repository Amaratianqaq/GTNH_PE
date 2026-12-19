(function (root) {
  'use strict';
  root.GMNH = root.GMNH || {};

  // 多方块表种子：石窑。layers 从下到上；每层 rows 从北到南；每行从西到东。
  // 字符 -> 角色（role）和可接受方块（accept）。控制器位置由唯一的 controller 格推导。
  root.GMNH.multiblockSeed = [
    {
      id: 'stone_kiln',
      name: '石窑',
      description: '3×3×3 石质窑体：底部/顶部为结构层，中间是带空腔和三种功能舱口的炉室。',
      pattern: {
        layers: [
          ['SSS', 'SSS', 'SSS'],
          ['SIS', 'SAS', 'CEO'],
          ['SSS', 'SSS', 'SSS']
        ]
      },
      parts: {
        S: { label: '结构外壳', role: 'structure', accept: { blocks: ['stone', 'cobblestone', 'stone_bricks', 'machine_casing'] } },
        C: { label: '控制器', role: 'controller', accept: { blocks: ['stone_kiln_controller'] } },
        I: { label: '物品输入舱口', role: 'item_input', accept: { blocks: ['hatch_item_input'] } },
        O: { label: '物品输出舱口', role: 'item_output', accept: { blocks: ['hatch_item_output'] } },
        E: { label: '能源输入舱口', role: 'energy_input', accept: { blocks: ['hatch_energy_input'] } },
        A: { label: '内部空腔', role: 'air', accept: { blocks: ['air'] } }
      },
      // 可设定的必需条件：结构方块下限不计功能舱口/控制器/空腔；
      // role 级条件可要求输入、输出、能源、流体、消音、维护等舱口；block 级条件可锁特定方块数量。
      minimums: {
        structure: 18,
        item_input: 1,
        item_output: 1,
        energy_input: 1
      },
      minBlockCounts: {
        stone: 4
      },
      rotatable: true,
      notes: '控制器在中间层正面左端；四向旋转均可检测。允许 S 位置使用 stone/cobblestone/stone_bricks/machine_casing。'
    }
  ];
})(typeof globalThis !== 'undefined' ? globalThis : this);

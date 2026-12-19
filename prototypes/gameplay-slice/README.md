# GMNH 玩法纵切 01：石世界 + 统一内容表 + 多方块注册器

这是 GMNH 方向的首个玩法纵切原型（2026-12-19）：**ASCII 主屏 + 非 ASCII 真等距像素立体预览**。它验证三件事：

1. **多方块结构注册器**：导入方块库，注册时校验结构模式、舱口、最少结构方块等条件；运行时按四个 90° 朝向检测。
2. **统一内容表**：`GameTables` 同时管理方块库 / 物品表 / 配方表 / 多方块结构表，并做跨表引用校验。
3. **初步游戏地图**：32×24×8 的有限石质地图（stone/air）；**立体像素主视图占主要区域**，右上角是缩小的只读 ASCII 主屏总览。点“进入鼠标环视”后锁定鼠标即可无边界环视（无需按住）；环视中按住 Alt 用编辑光标在 3D 内左键挖/右键放；按住 WASD 按固定节奏连续移动，斜向不能穿墙角；**脚下无支撑会受重力下落，空格跳跃高度 1 格**；有 **9 格物品栏 + 27 格背包**。

零依赖 HTML/Canvas + 自写 JavaScript。仍是原型、未接正式技术栈/生产引擎；不要把它当作旧网页原型的迁移结果。

## 快速运行

直接用 Chrome / Edge 打开 `index.html`。无需安装依赖、无需服务器。

- **游戏页签**：**真等距像素立体主视图**居中占大块区域（以玩家为中心的局部 7×7×7）；右上角悬浮一个缩小的 **ASCII 主屏总览**（32×24，当前 Z 层，玩家 `@`，只读）。
  - **鼠标环视（指针锁定，无边界）**：点 **“进入鼠标环视（锁定鼠标）”**（或环视中按 `Esc`/再点按钮退出）。锁定后鼠标不再受屏幕边缘限制，直接滑动鼠标即可持续转动视角，不需要按任何键。左右=yaw（向右滑=逆时针、向左滑=顺时针）；上下=俯仰角（**向上滑=抬头，俯角减小；向下滑=低头，俯角增大**；范围10°–80°，默认35.264°等距）。`Shift` 可微调（×0.16）。
  - **环视中编辑（按住 Alt）**：指针锁定期间按住 `Alt` → 相机暂停转动，屏幕中心出现**虚拟编辑光标**；移动鼠标把光标移到方块面（金色描边+底部目标条），**左键挖掉方块并把对应物品放回物品栏 / 右键在该面外侧一格放当前手持物品的可放置方块**；松开 Alt 回到环视。虚拟光标被限制在画布内，不会跑到屏幕外。
  - **未锁定时编辑**：普通鼠标光标也能直接悬停/点击方块面挖放，鼠标移动不会自动转视角（避免光标飘移）；要环视时再点“进入鼠标环视”。Z 层切换、右上 ASCII 总览点击不会编辑世界。
  - **按住 `W`/`A`/`S`/`D` 连续移动**：相对当前预览朝向在同一层移动 `@`（W=屏幕上方、S=下方、A=左、D=右；地图格吸附到最近8向，可走斜向）。**移动节奏固定 220ms/格（约4.55格/秒）**；按下的首个按键立即走1格，之后按定时器连续走，不受系统键盘重复率影响；同时按住两方向键合成该朝向的斜向/正交方向（相反键抵消）。界面 `预览相对移动` 一行实时显示对应地图方向；旋转/俯仰后方向同步变化。
  - **斜向禁穿墙角**：斜向一步要求目标格和两条正交侧邻格都为 `air`；只要有一侧是石头就拒绝（严格规则，不从两块石头的对角缝隙穿过）。鼠标/焦点离开页面或切页签会清空按住状态。
  - **重力与跳跃**：每 30ms 检查一次脚下（z−1）是否有固体支撑；无支撑进入下落，约 120ms 下降一格，直到落到支撑面。**空格**在站立且头顶不是固体时起跳：玩家 `z+1`（高度正好 1 格），顶点保持 140ms 后受重力落回；空中不能二段跳。跳跃中可继续按住 WASD 横向移动，可落到高 1 格的相邻台面。头顶被挡时拒绝跳跃；HUD 玩家坐标后显示“站立/跳跃顶点/下落中”。
  - **物品栏与背包**：9 格物品栏（物品栏/快捷栏）+ 27 格背包。点击物品栏槽或按 `1–9` 选择手持；`Shift+点击`物品栏槽把整组移到背包；点击有物品的背包槽把整组移回物品栏并选中；`E` 开/关背包。堆叠上限读取统一物品表（stone/stone_bricks=99、machine_casing=32、glass=64 等）。初始示例：物品栏 石头×16、机器外壳×4、玻璃×4、石砖×8；背包 煤×8、铁矿石×4、原木×4。
  - **放置/拾取与物品联动**：左键挖的方块若在物品表有 `placeBlock` 对应项，则 +1 对应物品（背包满则拒绝挖掘）；右键放置当前手持物品的 `placeBlock` 并 −1，当前为空/不可放置/外侧不是空气会拒绝。
  - 右上角 ASCII 总览：`Z−`/`Z+`（或 `[`/`]`）查看层；`@` 只显示在玩家所在层。**总览只读**，挖放在立体主视图内完成。
  - 视角按钮：`yaw −45°/+45°`（−45°=逆时针 / +45°=顺时针）、`俯角 −10°/+10°`、重置、自动逆时针旋转；真等距投影与 `isometric-pixel` v8 同参数。
  - `在西南方放置测试石窑`：用注册的 `stone_kiln` 模式在 `(13,17,4)` 控制器处 stamp 并立即 `scanMultiblocks`；成功后状态栏显示“1（石窑）”。这是开发测试按钮，不扣库存。
  - `重置地图 & 库存`：回到初始石地图和库存。
- **内容表与注册器页签**：方块库搜索、物品表、配方表、多方块结构表。搜索支持 id、中文名、类别、标签、别名；例：`stone`、`石头`、`hatch energy`、`流体 输入`。

## 文件

| 文件 | 作用 |
|---|---|
| `src/blocks.js` | **主体方块库**：29 个方块（stone/air、土/木/矿/流体、机器外壳、控制器、8 类舱口），带 `category/tags/solid/glyph/color`；`GMNH.BlockLibrary.search()` |
| `src/content-items.js` | 物品表种子：16 个物品，含可放置方块映射、堆叠、字形/颜色 |
| `src/content-recipes.js` | 配方表种子：9 个配方（6 个工作台、3 个石窑）；可带 `energyPerTick` |
| `src/content-multiblocks.js` | 多方块表种子：石窑 `stone_kiln`，3×3×3，含控制器、物品输入/输出、能源输入舱口、内部空腔与结构外壳 |
| `src/tables.js` | **`GameTables`**：统一管理、跨表校验、搜索、多方块注册/规范化、四向检测/全图扫描、开发用 stamp |
| `src/world.js` | **`StoneWorld`**：32×24×8 有限地图，底层/地表全石头，z=4 有确定性石凸柱；移动/斜向墙角阻挡/支撑与可跳跃判定/局部立方体/重置 |
| `src/inventory.js` | **`Inventory`**：9格物品栏+27格背包纯数据模型；堆叠、选择、消耗、在物品栏和背包两区间查找可合并/空槽、槽间移动/交换 |
| `src/preview.js` | **`PixelPreview`**：真等距（俯角 asin(1/√3)）像素预览；只画暴露的朝前可见面、深度排序；连续 yaw |
| `src/app.js` | 界面接线：ASCII 主屏、连续移动/重力/跳跃、3D 挖放与物品联动、物品栏/背包 DOM、状态、页签、内容表/搜索/多方块渲染 |
| `index.html` / `styles.css` | 页面与式样 |
| `tests/content.test.cjs` | 纯 Node 测试：方块搜索/表校验/石窑四向检测/舱口角色/地图交互/斜向墙角阻挡/重力支撑与跳跃判定/Inventory（12 项） |
| `tests/browser-verify.cjs` | 可选 Playwright 无头浏览器验收脚本（非运行时依赖） |
| `screenshots/` | `game-initial.png` / `game-after-look.png` / `game-inventory.png` / `game-after-kiln.png` / `tables.png` / `layout-1024.png` / `browser-verification.json` |

## 多方块注册器：schema 与功能

开发者通过 `new GMNH.GameTables({items, recipes, multiblocks})` 创建统一表，然后 `tables.registerMultiblock(def)`；也可用 `new GameTables({...})` 传种子。定义示意：

```js
tables.registerMultiblock({
  id: 'stone_kiln', name: '石窑',
  pattern: { layers: [
    ['SSS', 'SSS', 'SSS'],   // z=0 底层
    ['SIS', 'SAS', 'CEO'],   // z=1 中层
    ['SSS', 'SSS', 'SSS']    // z=2 顶层
  ]},
  parts: {
    S: { role: 'structure', accept: { blocks: ['stone', 'cobblestone', 'stone_bricks', 'machine_casing'] } },
    C: { role: 'controller', accept: { blocks: ['stone_kiln_controller'] } },
    I: { role: 'item_input',  accept: { blocks: ['hatch_item_input'] } },
    O: { role: 'item_output', accept: { blocks: ['hatch_item_output'] } },
    E: { role: 'energy_input',accept: { blocks: ['hatch_energy_input'] } },
    A: { role: 'air',         accept: { blocks: ['air'] } }
  },
  minimums: { structure: 18, item_input: 1, item_output: 1, energy_input: 1 },
  minBlockCounts: { stone: 4 },
  rotatable: true
});
```

**坐标约定**：`layers` 从下到上（z）；每层 `rows` 从北到南（y）；每行从西到东（x）。`controller` 字符全模式恰好一个，规范化后给出 `controller` 局部坐标 / `controllerBlockIds`。

**注册校验（`registerMultiblock`）**：

- id 合法且唯一；name 非空；`pattern` 是规则长方体，尺寸 ≤64，行宽/深度一致；模式字符不能是空白（空气必须用显式字符）。
- 所有字符在 `parts` 有定义；`accept` 至少给出 `blocks` / `tags` / `anySolid` 之一；引用方块与标签必须在主体方块库存在。
- `role` 支持：`structure`、`controller`、`item_input`、`item_output`、`energy_input`、`energy_output`、`fluid_input`、`fluid_output`、`muffler`、`maintenance`、`air`、`wildcard`。
- **controller 恰好一个**；air 角色只能匹配 `air`；非 air 角色不能接受 air。
- `minimums`：按角色设下限。**`structure` 下限只统计 role==='structure' 的格，明确不把控制器、物品/流体/能源舱口、消音/维护、air 或 wildcard 算进去。**
- `minBlockCounts`：按具体方块 id 设下限，且下限不能超过模式中能接受该方块的格数。
- `rotatable`（默认 true）：检测四向 90° 旋转；`minimums.*` 不能超过模式中该角色格数。失败抛出带 `[GMNH 内容表]` 前缀的 Error。

**运行时检测（`checkMultiblock(world, 'stone_kiln', {x,y,z}, facing)`）**：

- 按控制器位置和 facing 旋转模式（0..3 个 90°）；逐格验证实际方块是否匹配 accept（blocks/tags/anySolid）。越界返回 `null`（不视为 air）。
- 全部格匹配后，再核对 `minimums` 与 `minBlockCounts`；失败返回具体 `failures`: `block-mismatch`、`controller-block`、`role-minimum`、`block-minimum`、`facing-not-allowed`。
- 返回 `ok`、`facing`、`controllerPos`、`counts`（角色计数）、`blockCounts`、`structureCount`、`matchedCells`；`scanMultiblocks(world)` 全图找所有控制器方块并去重报告成形结构。
- `stampMultiblock(world, id, controllerPos, facing, {structureBlock, byChar})` 是**开发/测试辅助**，会用模式接受的首个方块自动放置；世界其它位置不动。不是玩家建造流程。
- 检测器不负责物品/能源实际吞吐、配方执行或爆炸；这些留给后续玩法纵切。

**石窑示例**：`S` 22 格、`C`/`I`/`O`/`E`/`A` 各1格；`minimums.structure=18`（比固定22格更宽的下限设定，可调），`minimums.item_input/item_output/energy_input=1`，`minBlockCounts.stone=4`。`S` 接受 stone/cobblestone/stone_bricks/machine_casing 四种结构方块。

## 统一内容表

- `tables.items` / `tables.recipes` / `tables.multiblocks` 是 `Map`；`listItems()` / `listRecipes()` / `listMultiblocks()` 返回数组。
- 注册顺序：物品 → 多方块 → 配方（配方 `station` 可为 `hand` / `crafting_table` / 已注册多方块 id）。
- 跨表校验：物品 `placeBlock` 必须存在于方块库；配方输入/输出必须引用物品且数量正整数、物品不重复；`station` 必须存在；`durationTicks>0`；`energyPerTick>=0`。
- `tables.searchBlocks(query, opts)` 委托主体方块库；`tables.summary()` / `snapshot()` 供 UI/导出。
- 当前数量：**29 方块 / 16 物品 / 9 配方 / 1 多方块**。

## 石地图与交互验证

- 地图 `32×24×8`，`StoneWorld` 只有 `stone` / `air`：z=0..3 全石底，z=4 按确定性哈希生成约18%石凸柱（玩家出生 `(16,12,4)` 周围2格清空）。所有凸柱/空洞，`localCube(3)` 以玩家为中心取7×7×7给预览。
- 移动只检查目标同层为 air 且在界内；被凸柱挡住时 UI 说明可在立体视图挖掉。库存16开始、挖+1、放−1。Z−/Z+ 可看其它层；预览始终围绕玩家。
- **立体主视图**为本项目已确认的**真等距像素**：默认俯角 asin(1/√3)，单位立方体外轮廓正六边形；可俯仰到 10°–80° 的 3D 正投影；只画面对相机的暴露面，按相机深度排序；连续 yaw；像素色块/轮廓/明暗/材质细节。主屏仍是右上角 ASCII 总览。
- **布局**：主视图 canvas 原尺寸 720×620、页面最大展示宽 1080px 居中；ASCII 总览缩为 300px 宽（窄屏240px）的绝对定位右上角浮层，不参与点击编辑；交互/说明/状态在主视图下方或底部浮层。
- **系统迭代（五轮）**：第一轮修正向右拖/滑为逆时针；第二轮加俯仰；第三轮改为**指针锁定环视**解决光标边界，并修正纵向：向上滑=抬头（俯角减小）；第四轮把 WASD 改为**按住连续移动 220ms/格**并加**斜向墙角阻挡**；第五轮加入**重力/1格跳跃**与**9格物品栏+27格背包**、3D 挖放与物品联动。WASD 方向由 `preview.getMovementBasis()` 按当前相机 `up/right` 做8向吸附。

## 已跑验证

**Node**（`node --test tests/content.test.cjs`）：**12/12 通过**。

- 方块搜索（中英文/标签/别名）；统一表数量与引用；石窑规范/角色计数/下限；四向 stamp+check 全通过且错朝向不通过；破坏/缺舱口/少石头给出 failure；额外测试覆盖 energy_output/fluid_input/fluid_output/muffler/maintenance 等全部功能角色；坏模式/坏引用/重复 id 均被拒绝；石地图映射、碰撞、局部7³随玩家更新；点击等价交互；**斜向目标 air 但两条正交侧邻格为 stone 时 `canMovePlayer`/`movePlayer` 均为 false；清空一条仍 false、两条都清空才可前进**；**重力 `hasSupport`/`canJumpUp` 支撑与头顶判定**；**Inventory 9+27 格、堆叠补满、选中消耗、不同物品交换、同物品合并、删除数量校验**。

**浏览器**（`tests/browser-verify.cjs`，Playwright 无头 Chrome，1440×1100，可选 Playwright 非运行时依赖）：**通过，0 个控制台错误**。

- 初始：玩家 `(16,12,4)`、viewZ=4、库存16、found=0；地图 stone=3204/air=2940；预览98面。
- 真键盘（默认 yaw −45°，屏幕上方=西南、右方=东南）`D`：玩家 `(16,12,4)→(17,13,4)`，再 `A` 回到原位；默认 `W`：`(16,12,4)→(15,13,4)`。
- **按住 `W` 的连续移动**：默认 yaw−45° 时0.3秒后到 `(14,14,4)`（首步立即 + 固定间隔的第二格，不是系统重复率）；再保持按住到0.65秒仍停在 `(14,14)`（下一格13,15是石头被挡）；松开后0.3秒位置不变。
- **墙角阻挡**：把 `(17,12)` 与 `(16,11)` 设为 stone、对角目标 `(17,11)` 为 air；按默认基准的 `S`（NE方向 `(+1,−1)`）后玩家仍在 `(16,12,4)`，消息提示“斜向被墙角挡住…不能穿墙角”。
- 设 yaw=90°（屏幕上方=北、右方=西）：`getMovementBasis()` 返回 forward `[0,-1]`、right `[-1,0]`；按 `D` 玩家 `(16,12,4)→(15,12,4)`（向屏幕右=西），不再反向。
- 点击右上角 ASCII 总览：stone 数量不变（只读）。
- 点“进入鼠标环视”：`document.pointerLockElement === #preview`，指针锁定生效。
- 锁定后不按任何键向右移动鼠标60 CSS px：yaw −45°→−61.8°（逆时针），俯角不变；再向上25px：俯角35.26°→30.76°（向上=抬头/俯角减小）。移动后仍保持锁定，无光标撞边。
- 锁定后 `Alt` 按下：`altAim=true`、虚拟光标 `(360,310)`，中心命中 stone 面 `局部(2,4,2)→世界(15,13,3) 面+z`，目标外侧 `(15,13,4)`。
- Alt 中真实右键：`(15,13,4)` 放置 stone，库存16→15，预览面98→100；随后同一光标命中新 stone 面（局部2,4,3 面+x），真实左键挖除该格，库存15→16、预览面100→98。松开 Alt 仍保持鼠标锁定；`exitPointerLock` 后锁定解除。
- 解锁后普通光标悬停可见 stone 面 `局部(6,0,3)→世界(19,9,4) +z` 并真实左键：变 air，库存16→17，预览面98→96；点击前后 yaw 保持−45°，光标移动不带动视角。
- **跳跃**：空格后约 50ms，玩家在 `(16,12,5)`、`verticalMode=apex`、grounded=false（正好上升1格）；约 390ms 后回到 `(16,12,4)`、grounded=true。全程最高 Z=5，没有超过1格。
- **无支撑下落**：挖空玩家正下方 z=1..3 三格；约 85ms 后在 `(16,12,3)`、falling（已开始下落）；约 525ms 后落到 `(16,12,1)`、grounded=true（z0 基岩支撑）。
- **物品栏/背包 UI 初始**：9 个物品栏槽按钮、27 个背包槽按钮；hotbar 依次 stone16 / machine_casing4 / glass4 / stone_bricks8，backpack 起始含 coal8 / iron_ore4 / oak_log4，选中第1格，`hand-readout` 为“手持 [1] 石头 ×16 → stone”。
- 点物品栏第3格（glass）：selectedHotbar=2，手持显示“玻璃 ×4 → glass”；真实右键一个 stone 面外侧：目标格变 **glass**、物品栏第3格玻璃 4→3、预览面98→100。
- `Shift+点击`物品栏第3格玻璃：hotbar[2]=null、背包槽位 slot12=glass×3、选中槽仍为2（空）；再点击背包该槽：glass×3 移回 hotbar[2]、slot12=null、选中槽变为2。
- 点击测试石窑：found=1（stone_kiln，facing0，controller13,17,4），counts `{structure:22,item_input:1,item_output:1,energy_input:1,controller:1,air:1}`，预览面 98→104。
- 内容页签 summary 29/16/9/1，物品行16、配方行9、多方块卡片1，搜索“石头”命中 stone，详情显示“石头 stone”。
- 重置：玩家回 `(16,12,4)`、库存16、found=0；1024×768 无横向溢出；无控制台错误。
- 截图：[game-initial.png](screenshots/game-initial.png)、[game-after-look.png](screenshots/game-after-look.png)、[game-inventory.png](screenshots/game-inventory.png)、[game-after-kiln.png](screenshots/game-after-kiln.png)、[tables.png](screenshots/tables.png)、[layout-1024.png](screenshots/layout-1024.png)、[browser-verification.json](screenshots/browser-verification.json)。

## 已知边界

- 原型里的“测试石窑”按钮和 `stampMultiblock` 是开发辅助，不扣库存；不是生产建造 UI。还没有真实采集计时、掉落物实体、合成、供电、能量网络、配方时间/离线、机器运行或物品传输；挖方块是直接入包。
- 地图固定、无攀爬/自然生成；重力为离散步进（每120ms一格、跳跃顶点保持140ms），不是连续物理引擎；只用于验证交互与预览；无存档。初始示例物品仅用于验收物品栏/背包/手持放置，不是最终经济设定。
- 立体视图内的挖放仅限玩家周围 7×7×7 局部窗口；右键放置遵循目标面法线，外侧越界/非空气会拒绝。视角用浏览器 Pointer Lock：锁定后鼠标移动只传相对位移（无光标边界）；按 Esc 退出。环视中的编辑用 `Alt` 切换的虚拟光标，未锁定时普通光标可直接编辑。`GMNH_SLICE.toggleCell()` 只保留给程序化测试，不作为界面交互。
- `scanMultiblocks` 是每事件一次的全图扫描（世界很小）；不是面向大世界的性能实现。检测只支持绕竖轴四向，不镜像；没有结构内外完整封闭性/额外方块惩罚等高级规则。
- 物品/配方/方块值均为首批原型种子，未同步到旧 Java/Spring 线；本目录是新增、独立、未提交的玩法纵切。

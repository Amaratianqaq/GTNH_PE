# ADR 0001：石器时代内容模型与接口骨架

| 项目 | 内容 |
|---|---|
| 状态 | 已采纳（S1.1–S1.13 已落地并发布 v0.2.0：冶炼炉熔铸/3×3 蓝图、铁制工具组/条件零件、青铜收束/旧线、任务书/奖励、schema v3、平衡模拟/×5.5、发布收尾；W1.1–W1.3 已落地世界架构、世界模型/生成器与 SaveGame.world schema v4；GameState 字段不变，真实多方块摆放待 W1.8） |
| 日期 | 2026-12-17 |
| 关联任务 | S1.1；直接影响 S1.2、S1.3、S1.6、S1.8、W1.1、W1.3、W1.8 |
| 关联文档 | [荒野手作设计草案](../design/stone-age.md)、[任务拆分与恢复面板](../plans/wilderness-and-world-map.md) |

## 1. 背景

当前内核只有四类“会产生玩法结果”的内容：`GatherActionDef`（手工采集）、`BuildingDef`（可建/可放设备）、`RecipeDef`（设备循环配方）、`MilestoneDef`（里程碑）。它们足以验证“采集 → 烧炭 → 熔炼 → 蒸汽”，但无法表达石器时代必需的三件事：

1. **制作**：没有设备的徒手制作（如处理沙砾）、需要在工作台完成的制作、以及同一条配方多个输出。
2. **工具**：工具是制作/采集的条件，有不被配方消耗的耐久、会损坏、可修理；不是普通材料。
3. **多方块与图纸**：焦炉、冶炼炉的物理占地和控制器/端口约束必须有一份内容定义，地图层、配方层和 UI 才能引用同一份数据。

与此同时，S1.1 只应建立**可验证的定义与校验骨架**，不提前决定全部数值、不引入 ECS/脚本引擎、不改动现有玩法状态与存档格式。

## 2. 决策摘要

- 新增四类内容定义：`ToolDef`、`CraftingStationDef`、`CraftingRecipeDef`、`StructureBlueprintDef`；`ToolRequirement` 只作为制作配方的值对象。
- **设备配方 `RecipeDef` 保持原语义**：属于某类可建/可放设备实例，在 `GameEngine.advance` 中自动循环。制作配方属于**制作站**，由后续新增的单一“当前制作任务”推进，不建造成设备实例。
- **工具与工具条件**：`ToolDef` 以 `(family, tier)` 表示工具类别和可用等级；制作配方用 `ToolRequirement(family, minTier)` 提出要求。工具不被配方消耗，使用只减少耐久。
- **燃料与流体先保持普通资源计数**：S 轨首版不新增 `FluidDef` 或管网类型；燃料作为配方输入，杂酚油/熔岩/熔融金属按整数资源单位记账，`ResourceDef.category` 负责界面分类。真正的管网、容量与槽位留给 W 轨。
- **蓝图用 2D 网格元数据首版**：`StructureBlueprintDef` 由行 token + legend + 控制器坐标组成，`BuildingDef` 增加可选的 `blueprintId` 引用。S1.1 只校验形状；旋转/共墙/地块选择器语义由 W1.1/W1.8 定稿。
- **目录与 JSON 立即暴露新列表**：`ContentCatalog` 与 `/api/catalog` 增加四个空列表；现有前端会忽略未知字段，内置内容包在 S1.1 仍不注册任何新条目。
- **状态与存档演进**：S1.1 为 v1；S1.2 引入 schema v2 加入制作槽/工具耐久与 v1→v2；S1.3–S1.9 不再升版；**S1.11 因持久化 `claimedQuests` 升到 schema v3 并补 v2→v3**；W1.3 的世界状态将在此之后升到 v4（见 §4 迁移表）。

## 3. 具体模型

### 3.1 工具：`ToolDef` 与 `ToolRequirement`

```java
public record ToolDef(
        String id, String name, String icon, String description,
        String family, int tier, int maxDurability,
        Map<String, Integer> repairCost) {}

public record ToolRequirement(String family, int minTier) {}
```

- `id` 是具体工具（如 `flint_pickaxe`、`iron_hammer`）；`family` 是工具类别（如 `pickaxe`、`hammer`、`saw`）；`tier` 从 1 起，越高代表材料/等级越好；`maxDurability > 0`。
- `repairCost` 是把未满/损坏工具一次修到满耐久的资源成本；空 map 表示不需要材料。7 参数旧构造器保留并默认空成本，S1.3 起真实工具由内容包指定成本；校验会确认成本资源存在且数量为正。
- 制作配方可以要求“任意一把 `family`、`tier ≥ minTier` 的可用工具”。不强制具体工具 ID，便于以后替换材料而保持配方不变。
- 配方校验会确认：`toolRequirements` 非空列表、同一配方对同一 `family` 最多一条、并且目录里确实存在满足条件的 `ToolDef`。否则内容错误在启动时暴露。
- 运行时（S1.3）的选择规则预先钉死：从所有已拥有、耐久 > 0 且满足要求的工具中，选 `tier` 最低的一把；同 tier 选当前耐久最低的一把；再按工具 ID 字典序破平。这样不会为了普通制作先用掉更好的工具，且结果确定。
- 工具在“周期开始”时消耗耐久（具体每次消耗多少由工具/配方属性在 S1.2 ADR 或实现中确定，首版先定为 1）；**本周期仍会完成**，随后耐久为 0 的工具视为损坏，后续配方不会选它。修理配方/动作把耐久补回 `maxDurability`，不会永久丢失工具。运行状态只保存“拥有的工具 → 剩余耐久”，不保存派生的 broken 标志。
- **采集行动也使用同一工具规则**：`GatherActionDef` 增加可选的 `toolRequirements`（7 参数旧构造器默认空列表）。周期开始时若无需工具或能选到可用工具就扣耐久并启动；无可用工具时行动停在进度 0 等待，不产出、不扣任何东西；`repairTool` 后排下次推进自动恢复。切换行动不会退回已经在本周期扣除的耐久，已经开始的本周期仍会完成。
- **修理**：`GameEngine.repairTool(state, toolId)` 要求工具已拥有且未满；按 `repairCost` 扣一次资源并直接补满。满耐久时是无操作（state 原样返回）；无资源或未拥有则抛错。它不占制作槽、不改变当前周期进度；首版是即时修理，不另设修理队列。

**不在 S1.1 做**：工具实例品质、多个同名工具、Tinkers 词条/部件替换；这些需要时再迁移，不预先塞进记录。

### 3.2 制作站与制作配方：`CraftingStationDef` / `CraftingRecipeDef`

```java
public record CraftingStationDef(
        String id, String name, String icon, String description,
        String requiredAge, String requiredBuildingId) {}

public record CraftingRecipeDef(
        String id, String stationId, String name, String description,
        String requiredAge, long durationMillis,
        Map<String, Integer> inputs, Map<String, Integer> outputs,
        List<ToolRequirement> toolRequirements) {}
```

- `requiredBuildingId == null` 的制作站无需建筑，例如 `hands`（徒手制作）；非空时该建筑必须已经建成，例如 `workbench` 制作站引用工作台建筑。制作站不是 `MachineState` 实例。
- 制作配方属于 `stationId`，写入 `inputs`（必须非空）、`outputs`（资源输出，可为空 map）与 `toolOutputs`（工具 id 列表，可为空列表），两者至少一项非空；支持多资源输出与工具产出，`durationMillis > 0`，并可带 0 条或多条工具要求。旧的 8/9 参数构造器保留，`toolOutputs` 默认空列表。
- **工具产出（S1.4）**：`toolOutputs` 中的每个 id 必须是已注册 `ToolDef`，同一配方不得重复。资源在制作周期完成时入库；工具则获得满耐久（已拥有但损坏/未满的同 id 工具被修满；已经满耐久时不产生新的入库项）。`AdvanceOutcome.gains` 用工具 id 记录“获得/修满一把”的产出，供离线报告与客户端展示。
- 可用性 = 时代满足 `requiredAge` 且制作站要求（若需要建筑）已建成。`requiredAge` 不能早于制作站或所需建筑的解锁时代。
- 运行时（已实现于 S1.2）只设一个“当前制作任务”槽：同一时间玩家只能推进一条制作配方，它和手工采集行动、设备循环并行。选定/切换时重置制作进度；切换前界面确认；一次周期在开始时扣除输入与工具耐久，完成时入库输出。工具/输入不足时待机，不静默吞唯一关键物品。
- **进度字段代替独立 active 标志**：`craftingProgressMillis == 0` 表示当前没有已预扣原料的周期（刚选中、等待启动，或恰在周期边界完成）；`>0` 表示本周期原料与工具耐久已经扣除。`advance` 一旦成功启动制作周期就必然推进正时长，因此返回/写盘的状态不会出现“已扣料但零进度”的歧义；`selectCrafting` 后直接保存的状态只表示已选择、尚未扣料。
- **争用顺序**：同一事件时刻，先尝试启动当前制作任务（扣共享原料与工具耐久），再尝试启动采集行动（按需扣工具耐久），最后让自动设备按实例顺序启动；设备之间原有的贪心顺序不变。这样玩家明确选定的制作/采集不会被自动设备插队。
- 为什么不让工作台成为普通 `RecipeDef` 设备：徒手制作没有设备实例；制作需要工具条件、单任务槽与不同的 UI 语义。强行共用会让 `MachineState` 既表示自动设备又表示制作站，破坏现有设备模拟的清晰性。
- 现有 `RecipeDef` 在 S1.1 **不增加工具字段**。如果后续证明某些机器配方也需要工具条件，再以兼容方式扩展；首版铁工具/板材相关工具条件走 `CraftingRecipeDef`。

### 3.3 燃料与流体的 S 轨简化

- 首版没有新的流体类型。`ResourceDef.category = "fluid"` 已足够把杂酚油、熔岩、熔融金属、水等分组展示；所有数量是整数资源单位。
- 燃料作为配方的显式输入：例如熔炉配方可直接消耗“原木 1 份”或“木炭 1 份”；冶炼炉首版以每批配方消耗 1 份熔岩。它没有 Minecraft 的燃烧时间缓冲，但**材料关系与每次消耗可被确定性结算**，且不会先造一个半成品燃料系统。
- GTNH 的“250L 杂酚油/一根原木”在内容文档中保留对应关系，本地显示为整数单位（如 1 份）；如果将来要展示升/毫桶，只在展示层换算，不改变存档语义。
- 真实流体容器、管道拓扑、容量上限与槽位属于 W 轨的容器/后续阶段；S 轨不预先实现 `FluidDef`、`FuelDef` 或 `EnergyNetwork`。

### 3.4 多方块蓝图：`StructureBlueprintDef` 与 `BuildingDef.blueprintId`

```java
public record StructureBlueprintDef(
        String id, String name, String icon, String description, String requiredAge,
        int width, int height,
        List<String> rows, Map<String, String> legend,
        int controllerX, int controllerY,
        boolean allowRotation, boolean allowWallSharing) {}
```

示例（仅说明格式，不是最终焦炉数值）：

```text
rows = ["B B C", "B . B", "B B B"]
legend = { B: "tag:oven_brick", C: "tag:oven_controller", .: "air" }
controller = (2, 0)，allowRotation = true，allowWallSharing = true
```

- S1.1 校验：宽高 > 0；行数严格等于 height；每行按空白拆分的 token 数严格等于 width；每个 token 在 legend 中有映射；legend 键值非空；控制器坐标在蓝图内。
- token 的选择器语义（`tag:`、具体地块 ID、`air` 等）、旋转后的控制器/端口朝向、相邻蓝图共墙与结构失效，由 W1.1/W1.8 在已有定义上实现；不塞进内容注册阶段。
- `BuildingDef` 增加可选 `blueprintId` 组件，并保留原有 7 参数构造器（默认 `null`），所以现有 7 个蒸汽内容建筑不改一行；只有当 `blueprintId` 非空时才要求目录中存在对应蓝图。S1.6/S1.8 会把焦炉/冶炼炉设备指向各自蓝图。
- 蓝图元数据按默认 D2 **俯视 2D 网格** 设计。如果用户在 D2 改选侧视多层建筑，必须先在 W1.1 修改本记录再写地图代码；S 轨首版不依赖它即可运行。

### 3.5 目录、校验与 API 暴露

- `ContentCatalog` 新增 `tools()`、`craftingStations()`、`craftingRecipes()`、`structureBlueprints()`、`findTool` / `findCraftingStation` / `findCraftingRecipe` / `findStructureBlueprint`、`craftingRecipesForStation`。
- `ContentCatalog.Builder` 新增 `tool(...)`、`craftingStation(...)`、`craftingRecipe(...)`、`structureBlueprint(...)`；都走现有 `put(...)` 的重复/空 ID 汇总校验。
- 新增校验会在 `build()` 时汇总：工具 tier/耐久、制作站所需建筑引用与时代、蓝图网格与控制器、设备蓝图引用、制作配方站点/时长/输入输出/工具要求。制作配方输出同时计入已有“最早产出时代”表，供未来里程碑条件检查。
- `CatalogResponse`（`/api/catalog`）追加四个数组：`tools`、`craftingStations`、`craftingRecipes`、`structureBlueprints`。当前离线内置目录中它们都是空数组；前端无需改动即可忽略未知字段，后续任务再用它们渲染 UI。

## 4. 状态与存档演进

本 ADR 明确后续迁移顺序，避免两个轨各自加字段造成重复升版：

| 阶段 | schemaVersion | 状态变化 | 迁移要求 |
|---|---:|---|---|
| S1.1（已完成） | 1 | 无；只加静态定义 | 无 |
| S1.2（已完成） | 2 | 增加 `activeCraftingId`、`craftingProgressMillis`、`toolDurability`（预留，先为空） | 实现 v1→v2：旧档补默认值（null/0/空 map）；读档支持 v1 与 v2 |
| S1.3（已完成） | 2 | 启用 `toolDurability` 的采集消耗、损坏等待与修理逻辑，不再加字段 | 用 S1.2 的迁移测试覆盖旧工具默认空档；新增工具 roundtrip 测试 |
| S1.11（已完成） | 3 | 增加 `claimedQuests` 任务领取状态 | 实现 v2→v3（补空集）并保留 v1→v2→v3 链式迁移；当前读 v1/v2/v3，写回 v3 |
| W1.3（待做） | 4 | 加入 `world` 状态（按 W1.1 划分归属） | 实现 v3→v4 并链式迁移 v1→v2→v3→v4；旧档不会因缺少世界字段被拒 |

`toolDurability` 首版是 `Map<String, Long>`：键为 `ToolDef.id`，值为剩余耐久（0 表示已拥有但损坏；无键表示未拥有）。本版不保存同名工具的多个实例；`maxDurability` 从当前目录读取，调高上限不需要迁移；若下调上限，旧档可能越界，S1.3 必须提供夹取迁移或明确的校验/拒绝策略。

> 实施时若发现本表与原计划的字段名/迁移方式冲突，应先更新本 ADR，再改代码与计划页；不能让 schema 版本号在没有迁移的情况下跳变。

## 5. 被否决的替代方案

| 方案 | 否决原因 |
|---|---|
| 把所有制作塞进现有 `RecipeDef`，工作台当普通设备 | 徒手制作没有设备实例；工具条件、单制作槽、制作 UI 与自动设备循环语义不同；会污染 `MachineState` |
| 引入通用 ECS/脚本内容引擎 | 首版只需要几个强类型记录；ECS 会放大测试、存档迁移与 UI 成本，违背“小任务”拆分 |
| 现在就做流体/燃料管网 | 石器时代首版需要的是材料关系与可预期节奏；流体容器/管网应由世界轨真实需要驱动 |
| 把蓝图规则写在 world 包或前端里 | 内容定义、校验、UI 展示与地图实例化必须共用同一数据；否则会出现两套自相矛盾的焦炉规则 |
| 先加状态字段再说，不先写 ADR | 状态字段会立刻波及 GameState 构造器、所有测试夹具、存档 JSON 与校验，必须先定迁移顺序 |

## 6. 后果与后续任务

- S1.1 只新增静态定义与校验；S1.1 当时现有 21 项测试行为不变，新增 3 个内容骨架测试。S1.2 在这些定义之上启用制作行为，当时**内置内容包尚未注册制作配方**，正常新档玩法与数值保持原样。
- S1.2 已补齐：制作任务槽与 `advance` 行为、`GameState` schema v2 与 v1 迁移、命令/API、`SaveStateValidator` 校验与按条件显示的“手工制作”页；S1.4 已往内置目录加入首批真正的石器配方与工具来源。
- S1.3 已启用工具持有/消耗/修理；S1.4 已加入首批工具来源与石器配方；S1.6/S1.8 注册焦炉、冶炼炉内容与蓝图引用；W1.8 消费同一蓝图元数据做真实多方块校验。
- 本次代码入口：`game-core/.../content/ToolDef.java`、`ToolRequirement.java`、`CraftingStationDef.java`、`CraftingRecipeDef.java`、`StructureBlueprintDef.java`、`BuildingDef.java`、`ContentCatalog.java`；接口测试入口 `ContentModelSkeletonTest.java` 与 `GameApiTest.java`。

## 7. 实施记录

### S1.2（已完成）

- **规则**：`GameEngine.selectCrafting` / `stopCrafting` / `advance` 实现制作任务；`GameState` 追加 `activeCraftingId`、`craftingProgressMillis`、`toolDurability`。`advance` 在每次可能启动制作周期时先尝试制作，再启动设备；工具选择按 ADR 的等级/耐久/ID 规则，扣 1 耐久，0 视为损坏且仍保留在 map 中。分块推进与一次推进在制作/工具存在时仍相等。
- **存档**：`SaveGame.CURRENT_SCHEMA_VERSION = 2`。`JsonFileSaveRepository.load()` 读取 `schemaVersion`：1 → `LegacySaveV1` → `SaveMigrations.fromV1`（补 `null / 0 / 空 map`）；2 → 当前 `SaveGame`；其他版本拒绝并走既有坏档隔离。旧档迁移成功后写回 v2。
- **校验**：`SaveStateValidator` 增加当前制作配方是否已知/已解锁、制作站所需建筑是否建成、制作进度小于周期、工具 ID 已知且耐久不超过 `maxDurability`。
- **API**：`StateResponse` 增加 `activeCraftingId`、`craftingProgressMillis`、`toolDurability`；新增 `POST /api/commands/select-crafting`（`{"recipeId":"..."}`）与 `POST /api/commands/stop-crafting`。`/api/catalog` 的 `saveSchemaVersion` 现在是 2。
- **界面**：当目录中存在制作配方时，PC 导航增加「手工制作」页：按制作站分组，展示配方输入/输出/时间、工具要求与是否已有可用工具（绿色标识），支持开始、切换确认、停止确认与实时进度；内置目录尚无配方时该页不显示，现有导航保持三项。
- **验证**：`CraftingEngineTest`（8 项）、`SaveMigrationTest`（2 项）新增；`GameServiceTest` 增加 v1 启动迁移；`GameApiTest` 校验 schema 2、状态新字段与新命令。完整测试共 **35** 项，全部通过；临时目录中的无头 Chrome 对内置目录和含制作炉目录的 fixture 做了 UI 验证。UI 验证脚本不随仓库提交。

### S1.3（已完成）

- **规则**：`ToolDef` 增加 `repairCost`（旧 7 参数构造器默认空成本）；`GatherActionDef` 增加可选 `toolRequirements`（旧 7 参数构造器默认空列表）。`advance` 启动周期的工具优先级固定为 **制作 → 采集 → 自动设备**；采集没有可用工具时停在进度 0 等待，输出只在周期完成时入库。工具耐久为 0 时仍保留在 `toolDurability` 中表示损坏。
- **不额外做装备槽**：不提供手动暂停工具、切换工具或为每个配方绑定具体工具；每周期从已拥有且耐久足够的工具中按同一确定性规则自动选。停机原因只有缺工具/缺原料，修复后自动继续。
- **修理**：新增 `GameEngine.repairTool(state, toolId)`，已拥有且未满的工具按 `repairCost` 扣一次资源并恢复到 `maxDurability`；满耐久返回原 state；未拥有/资源不足抛 `GameCommandException`。不占制作槽，不改变正在推进的周期。
- **API**：新增 `POST /api/commands/repair-tool`（`{"toolId":"flint_axe"}`）；`StateResponse` 的 schema 字段不变，仍为 v2。
- **界面**：采集行动卡显示工具要求（缺少可用工具时红色标注并显示“等待工具”，修复后自动恢复）；「手工制作」页新增「随身工具」区，显示耐久条、损坏标记、修理成本与修理按钮。内置目录无工具时该区不显示。
- **验证**：新增 `ToolDurabilityEngineTest`（7 项：采集磨损/损坏停止、等待后修理恢复、修理归属/材料校验、周期中修理不重置进度且不重复扣耐久、切换行动不退款、制作先于采集争用工具、含采集工具的分块等价）；`SaveMigrationTest` 增加 v2 工具耐久 roundtrip；`GameApiTest` 增加修理未知工具的错误契约。完整测试共 **43** 项，全部通过；Playwright fixture 验证了等待工具、红色缺失 chip、损坏工具带、修理后扣料与恢复、内置目录导航不变。实现细节：`GameEngine`、`ContentCatalog`、`GameService`/`GameController`、[app.js](../../game-server/src/main/resources/static/app.js)、[styles.css](../../game-server/src/main/resources/static/styles.css)。

### S1.4（已完成）

- **内置起手链**：新增资源 `planks`（木板）、`sticks`（木棍）、`gravel`（沙砾）、`flint`（燧石）；工作台建筑 `workbench`（4 木板 + 4 木棍）；制作站 `hands`（无需建筑）与 `workbench`（需工作台）；4 把工具 `wood_axe`、`wood_pickaxe`、`flint_axe`、`flint_pickaxe`。
- **配方**：徒手 `split_planks`（1 原木 → 2 木板，1 秒）、`whittle_sticks`（1 木板 → 2 木棍，0.8 秒）、`knap_flint`（3 沙砾 → 1 燧石，1.2 秒）；工作台 `wood_axe` / `wood_pickaxe`（2 木板 + 2 木棍）与 `flint_axe` / `flint_pickaxe`（再加 2 燧石）；`axe_split_planks`（1 原木 → 4 木板，0.7 秒，需要任意可用斧）。3:1 徒手燧石比例保留为后续研钵的对照基线。
- **工具行动**：新增徒手 `gather_gravel`（2.5 秒 → 1 沙砾）；工具行动 `chop_with_wood_axe`（任意斧，2 秒 → 2 原木）、`fell_with_flint_axe`（燧石级斧，1.8 秒 → 3 原木）、`mine_with_pickaxe`（任意镐，2.5 秒 → 2 石块）、`quarry_with_flint_pickaxe`（燧石级镐，1.8 秒 → 3 石块）。工具基础耐久：木制 30、燧石 64；修复成本为木板 1，燧石工具另需燧石 1。
- **工具产出**：`CraftingRecipeDef` 增加 `toolOutputs`（保留旧 8/9 参数构造器），资源输出可为空但资源/工具至少一项非空；目录校验工具 id 存在且不重复。`GameEngine` 制作完成时授予或修满工具到 `maxDurability`，并把真实耐久恢复计入 `AdvanceOutcome.gains`；离线报告据此显示工具名与图标。
- **引导/界面**：导航四项（手工制作现在常驻）；新档引导更新为「采原木/沙砾 → 打制燧石、劈板、削棍 → 建工作台 → 做木/燧石工具 → 提速后建炭窑」。没有可用工具时，行动卡与工具门槛配方不提供开始按钮并红标缺失要求；有工具后立即出现按钮/绿色 chip。工作台在工坊页标为“制作站”，建成后提示去「手工制作」。短于 60 秒的非整秒周期显示小数秒（0.7/1.2/2.5 秒），避免四舍五入误导。
- **验证**：`ContentCatalogTest` / `ContentModelSkeletonTest` / `GameApiTest` 更新为 21 资源、10 行动、8 建筑、4 工具、2 制作站、8 制作配方；`CraftingEngineTest` 增加工具产出/部分修复/满耐久不重复计增益测试；新增 `StoneAgeStarterTest`（3 项：新档路线到工作台 13.6 秒与木斧 18.4 秒，预算 2/6 分钟；3:1 燧石链与燧石斧；缺斧时配方/行动等待、有斧后解锁）。`GameServiceTest` 增加离线制作工具的报告回归；完整测试共 **48** 项，全部通过。无头 Chrome 用真实新档检查 10 张行动卡、8 张制作卡、引导、工作台“制作站/材料不足”状态，并用真实目录 + fixture 验证无斧→有斧时行动/配方按钮与工具带（30/30）切换，1440 与 1024 视口均无横向溢出。

### S1.5（已完成）

- **土层材料**：新增资源 `sand`（沙）、`clay`（黏土）、`brick`（砖）、`fire_brick`（焦炉砖）；新增徒手采集 `gather_sand`（2.5 秒 → 1 沙）与 `gather_clay`（3 秒 → 1 黏土）。二者无工具门槛、无随机掉落。
- **熔炉**：建筑 `furnace`（石块 8 + 黏土 3，可建 2 台），4 个设备配方都显式把 `wood` 作为燃料输入：`furnace_copper`（铜矿石 2 + 原木 1 → 铜锭 1，5 秒）、`furnace_tin`（锡矿石 2 + 原木 1 → 锡锭 1，5 秒）、`furnace_brick`（黏土 2 + 沙 1 + 原木 1 → 砖 2，3 秒）、`furnace_fire_brick`（黏土 2 + 沙 1 + 沙砾 1 + 原木 1 → 焦炉砖 1，4 秒）。燃料按现有 `RecipeDef` 输入规则在周期开始与矿物/土料一起检查并扣除；缺燃料时整个周期不启动、不吞矿物或土料，已有旧 `smelter` 配方保持兼容。
- **研钵**：建筑 `mortar`（石块 2 + 燧石 1，可建 1 台），配方 `grind_flint`（沙砾 2 → 燧石 1，1.5 秒）；徒手 `knap_flint` 的 3:1 配方保留作对照。同样 6 份沙砾，研钵可得 3 燧石，徒手打制只得 2。
- **界面**：新建筑和配方完全由目录/通用设备卡渲染；新档指引、行动提示与玩法说明更新为「石块 + 黏土建熔炉、石块 + 燧石做研钵，研钵 2 沙砾→1 燧石，木火炼铜锡/烧砖与焦炉砖」。没有新增 schema 字段，存档仍为 v2。
- **验证**：新增 `FireAndSoilTest`（3 项：熔炉无燃料等待后燃木炼铜/锡；研钵 6 沙砾→3 燧石 vs 徒手→2；从空新档只靠采集、工作台与熔炉烧出砖 2 与焦炉砖 1，总用时约 73.5 秒）；`ContentCatalogTest` 计数更新为 25 资源/12 行动/10 建筑/19 设备配方/4 工具/2 制作站/8 制作配方；完整测试共 **51** 项全部通过。无头 Chrome 真实新档检查 12 张行动卡、25 项材料库、熔炉/研钵建筑卡、更新后的引导与帮助；fixture 检查熔炉/研钵运行行与四个熔炉配方的下拉显示；1440 与 1024 视口无横向溢出。

### S1.6（已完成）

- **蓝图元数据**：`coke_oven_blueprint`（`StructureBlueprintDef`）定义 3×3 空心焦炉：`rows = ["B B C", "B . B", "B B B"]`、`B=tag:coke_oven_brick`、`C=tag:coke_oven_controller`、`.=air`、控制器 `(2,0)`、`allowRotation=true`、`allowWallSharing=true`；`BuildingDef("coke_oven")` 的 `blueprintId` 指向它。S1.6 只校验并暴露此元数据，**未做真实地图摆放/成形校验**，供 W1.8 直接消费。
- **焦炉设备**：`coke_oven`（8 焦炉砖 + 8 石块，可建 2 台，时代 `frontier`）；仍沿用抽象设备 `RecipeDef`/`MachineState` 与共享库存，不建特殊规则分支。副产物就是 `RecipeDef.outputs` 的多输出，无需新引擎字段。
- **联产配方**：`coke_wood`（4 原木 → 3 木炭 + 1 杂酚油，6 秒）与 `coke_coal`（2 煤 → 1 焦煤，6 秒）。输入不足（例如只差一根原木）时整轮不启动、不扣任何原料；两台焦炉按设备实例顺序独立启动；每台完成周期同时入库两个输出并计入 `lifetimeProduced`。共享仓库无容量上限，满载停机留给 W1.9/W1.13a 的容器/结构接线验收。
- **新资源与来源**：`coal`（煤，行动 `gather_coal`，任意镐，4 秒 → 1 煤，每次耗 1 镐耐久）、`fiber`（植物纤维，行动 `gather_fiber`，徒手 2 秒 → 1 纤维）、`creosote`（杂酚油，焦炉副产物）、`coke`（焦煤）、`torch`（火把）。工作台制作配方 `torch`：杂酚油 1 + 木棍 1 + 纤维 1 → 火把 2，0.8 秒，无工具要求，可自动循环。
- **界面**：工坊建筑卡对带 `blueprintId` 的设备显示“蓝图 3×3”标签与说明 tooltip；设备卡沿用通用 `recipeFlow`，配方箭头右侧同时展示全部资源输出（木炭×3 与杂酚油×1；焦煤）。帮助文案提到焦炉、杂酚油、焦煤和火把。
- **验证**：新增 `CokeOvenTest`（3 项：差一根原木时整轮停机、补足后同时产出木炭 3 + 杂酚油 1 且不误计其他产物；两台焦炉并行及煤→焦煤不产杂酚油；火把消耗杂酚油/木棍/纤维的配方循环与缺料停机）；`ContentModelSkeletonTest` 补充蓝图行/图例/控制器坐标与建筑引用断言；`ContentCatalogTest` 更新为 30 资源/14 行动/11 建筑/21 设备配方/9 制作配方/1 结构蓝图，`GameApiTest` 断言焦炉蓝图经 API 暴露。完整测试共 **54** 项全部通过；无头 Chrome 真实新档检查 14 张行动卡（采煤缺镐→工具未备）、30 项材料库、11 张建筑卡、焦炉建筑“蓝图 3×3”标签，fixture 检查两台焦炉运行、两种配方的副产物与焦煤、进度条和 1440/1024 无横向溢出。

### S1.7（已完成）

- **矿点定义**：新增 `OreSiteDef`（id、name、icon、description、requiredAge、resourceId、siteType、yieldPerHarvest、harvestDurationMillis、toolRequirements、guaranteedInStartingArea、harvestActionId），`ContentCatalog`/Builder 增加 `oreSites()` / `oreSite(...)` / `findOreSite(...)`，`/api/catalog` 增加 `oreSites` 数组（当前 6 项；`CatalogResponse` 其余字段不变）。`OreSiteDef` 的产出、周期、工具要求、解锁时代必须与 `harvestActionId` 指向的现有 `GatherActionDef` 完全一致（目录校验会拒绝漂移）；地图轨可直接复用同一份矿点/采集定义，无需另写一套数值。
- **6 处矿点与行动**：铜/锡 `outcrop` 露头（`gather_copper` 5 秒→1 铜矿石、`gather_tin` 6 秒→1 锡矿石，无工具；`guaranteedInStartingArea=true`，是新档确定性来源）；`small_ore` 富铜/富锡小矿（`prospect_copper` 3.5 秒→2 铜矿石、`prospect_tin` 4 秒→2 锡矿石，需要 `detector ≥1`）；`vein` 浅层铜/锡矿脉（`vein_copper` 3.2 秒→4 铜矿石、`vein_tin` 3.8 秒→3 锡矿石，需要 `detector ≥1` 且 `pickaxe ≥1`）。所有行动都是固定周期固定产出，不使用 RNG。
- **矿物探测器**：新增 `ToolDef("mineral_detector", family="detector", tier=1, maxDurability=48, repairCost={copper_ingot 1, flint 1})`；工作台制作配方 `mineral_detector`（木板 1 + 木棍 1 + 燧石 1 + 铜锭 1 → 工具 48 耐久，3 秒）。`advance` 在每个采集周期的工具选择/耐久消耗复用 S1.3 的规则；缺探测器的探测行动停在进度 0，补工具后自动继续。存档 schema 未增加字段，仍为 v2。
- **界面**：行动页新增「勘探情报」区（来自 `oreSites`），逐项展示矿点类型（保底露头/小矿/矿脉点）、每周期产量与时间、工具要求（缺失为红、有工具为绿）和“出生区保底”标签；探测/矿脉行动本身沿用通用行动卡与工具门槛按钮逻辑；帮助说明补充探测器配方。地图尚未上线，这里只展示/复用定义，不做世界坐标或实体。
- **验证**：新增 `ProspectingTest`（4 项：空新档徒手可在 5/6 秒得到铜/锡，6 处矿点与对应行动产出/周期/工具要求完全一致；无探测器时探测行动等待、有探测器后 3.5/4 秒得 2 矿石且单位时间产量均优于露头；矿脉缺镐停机、有探测器+木镐时各消耗 1 耐久而铜/锡矿脉得 4/3 矿石；探测器可在工作台制作并在损坏后以铜锭+燧石修理）。`ContentModelSkeletonTest` 增加坏矿点引用/类型/产量/周期/行动不一致的错误摘要；`ContentCatalogTest` 更新为 18 行动/5 工具/10 制作配方/6 矿点，`GameApiTest` 断言 6 处矿点经 API 暴露。完整测试共 **58** 项全部通过；无头 Chrome 真实新档检查 18 张行动卡、6 张勘探情报卡与“出生区保底”标签、探测行动缺器提示，fixture 中给矿物探测器后验证行动按钮/工具带/读条切换，1440 与 1024 无横向溢出。

### S1.8a（已完成）

- **通用规则**：`RecipeDef` 追加可选第 9 分量 `Map<String,Integer> reusableInputs`（保留原 8 参数构造器，默认空 map）。设备启动周期前同时检查普通 `inputs` 与 `reusableInputs`；前者在开始时扣除，后者只要求库存足够、不扣除。两组不能含同一资源（目录校验报错），未知资源/数量非法同样在 build 时拒绝。缺熔岩、缺熔融金属或缺少可复用模具时整个周期不启动，**不扣任何普通输入或模具**（共享仓库仍无容量上限；满载仍由 W1.9/W1.13a 验收）。
- **资源与来源**：新增 `lava`（熔岩，行动 `gather_lava` 8 秒→1，无需工具、确定性来源）、`molten_copper` / `molten_tin` / `molten_bronze`（熔融金属按资源单位记账，不建流体管网）、`clay_mold_ingot`（黏土锭模）与 `stone_mold_ingot`（石质锭模）。工作台制作：`form_clay_mold`（黏土 2→黏土锭模 1，1.2 秒）、`carve_stone_mold`（石块 3→石质锭模 1，2 秒）。
- **抽象冶炼炉与配方**：建筑 `smeltery`（砖 8 + 焦炉砖 4 + 铜锭 2，可建 1 台，当前 `blueprintId=null`，S1.8b 再接 3×3 蓝图；为抽象设备入口，不代表最终多方块）。5 个设备配方：`melt_copper_ore`（铜矿石 1 + 熔岩 1→熔融铜 1，4 秒）、`melt_tin_ore`（锡矿石 1 + 熔岩 1→熔融锡 1，4 秒）、`alloy_bronze`（熔融铜 3 + 熔融锡 1 + 熔岩 1→熔融青铜 4，6 秒）、`cast_bronze_clay`（熔融青铜 4 + 黏土锭模 1→青铜锭 4，2.5 秒，黏土模被消耗）、`cast_bronze_stone`（熔融青铜 4，`reusableInputs={石质锭模:1}`，→青铜锭 4，2.5 秒，模具保留）。每份矿石只熔出一份熔融金属，合金前后金属单位 3+1=4 守恒，没有隐藏的翻倍配方；旧的 `smelter` / `furnace` 配方保持不变。
- **界面**：`recipeFlow` 在输入组额外显示可复用输入的虚线 chip（如“石质锭模 ×1 不消耗”），普通输入/消耗品仍为实线 chip；帮助说明补充熔岩、矿石不翻倍、3:1 合金与模具单次/重复使用。设备/资源均由目录自动渲染，无额外状态字段（仍为 schema v2）。
- **验证**：新增 `SmelteryRulesTest`（4 项：铜/锡各 1 矿石经熔岩熔成 1 熔融金属，3 铜+1 锡合金成 4 熔融青铜并可用石模铸成 4 青铜锭；黏土模一次消耗、石模反复使用；缺熔岩、缺石模、不足熔融青铜时整轮不动且不扣黏土模/金属；熔岩与两种模具可从正常内容制得）。`ContentModelSkeletonTest` 增加 `reusableInputs` 与 `inputs` 重叠拒绝；`ContentCatalogTest` 更新为 36 资源/19 行动/12 设备/26 设备配方/12 制作配方；完整测试共 **62** 项全部通过。无头 Chrome 真实新档检查 19 张行动卡、36 项材料库、12 张建筑卡与抽象冶炼炉建筑、熔岩/熔融金属/模具图标；fixture 中已有运行中的冶炼炉石模浇铸，验证 5 个配方选项、熔融青铜输入、石质锭模虚线“不消耗”chip、进度条和 1440/1024 无横向溢出。

### S1.8b（已完成）

- **3×3 冶炼炉蓝图**：新增 `smeltery_blueprint`（`StructureBlueprintDef`）：`width=3, height=3`，`rows=["B B C","L . D","T B B"]`，`legend={B:tag:smeltery_brick, C:tag:smeltery_controller, L:tag:lava_tank, D:tag:smeltery_drain, T:tag:casting_table, .:air}`，控制器 `(2,0)`，`allowRotation=true`，`allowWallSharing=false`。中心为空气（1×1 内腔），外圈八格分别覆盖炉体（4）、控制器、熔岩容器、排液口、浇注台。`BuildingDef("smeltery")` 的 `blueprintId` 现指向该蓝图，工坊建筑卡自动显示“蓝图 3×3”标签。**只校验并暴露元数据**；真实地图摆放、旋转/共墙/成形校验归 W1.8/W1.13a/W1.13b，代码尚无地图层依赖。
- **部件模具与铸件**：新增资源 `clay_mold_axe_head`、`clay_mold_pickaxe_head`、`bronze_axe_head`、`bronze_pickaxe_head`。工作台配方 `form_clay_axe_mold` / `form_clay_pickaxe_mold`（各黏土 2 → 对应黏土模 1，1.2 秒）；冶炼炉配方 `cast_bronze_axe_head` / `cast_bronze_pickaxe_head`（各熔融青铜 2 + 对应黏土模 1 → 对应青铜铸件 1，1.8 秒，黏土模一次性消耗）。铸件为后续工具装配预留，当前不直接组成工具；熔铸单位守恒（2 熔融青铜 → 1 铸件），没有新增矿石翻倍路径；S1.8a 已确立的 3 铜+1 锡→4 青铜锭路线、黏土锭模一次性/石模可复用规则保持不变。
- **验证**：新增 `SmelteryBlueprintTest`（2 项：3×3 蓝图的每格行、全部端口图例、中心空气、控制器坐标、旋转/共墙标志与 buildings 引用；两种黏土部件模在工作台制作后分别浇铸青铜斧头/镐头，各消耗 2 熔融青铜与 1 只一次性模，冶炼炉共 7 个配方）。`ContentCatalogTest` 更新为 40 资源/19 行动/12 设备/28 设备配方/14 制作配方/2 张结构蓝图，`GameApiTest` 断言冶炼炉蓝图经 API 暴露。完整测试共 **64** 项全部通过；无头 Chrome 真实新档检查 40 项材料库（新增两种黏土部件模与两种青铜铸件）、14 张制作卡（含捏制黏土斧头模/镐头模）、冶炼炉建筑“蓝图 3×3”标签；fixture 中运行 `cast_bronze_axe_head` 的冶炼炉，验证 7 个配方选项、熔融青铜×2 与黏土斧头模输入、进度条、1440/1024 无横向溢出。

### S1.9（已完成）

- **六种铁制工具**：新增 `iron_hammer`（hammer）、`iron_file`（file）、`iron_saw`（saw）、`iron_screwdriver`（screwdriver）、`iron_wrench`（wrench）、`iron_shears`（shears）工具，均为 tier 3、`maxDurability=128`、修理成本铁锭 1；在青铜时代工作台用铁锭与木棍制作（铁锤 2 锭+2 棍/2.5 秒；铁锉 1+1/1.8 秒；铁锯 2+1/2.2 秒；铁螺丝刀 1+1/1.5 秒；铁扳手 2+1/2.2 秒；铁剪 2+1/2 秒）。全部沿用既有 `toolOutputs`、工具等级/耐久选择与修理规则。
- **工具条件板材/棒材/零件**：新增资源 `iron_rod`（铁棒）、`iron_gear`（铁齿轮）、`iron_screw`（铁螺丝）、`iron_wire`（铁丝）、`iron_frame`（铁框架）；6 个青铜时代工作台制作配方：`hammer_iron_plate`（铁锭 1→铁板 1，需 iron_hammer≥3，3 秒）、`file_iron_rod`（铁锭 1→铁棒 2，需 iron_file≥3，2 秒）、`saw_iron_gear`（铁板 1→铁齿轮 1，需 iron_saw≥3 + iron_file≥3，4 秒）、`screw_iron_screw`（铁棒 1→铁螺丝 2，需 iron_screwdriver≥3 + iron_file≥3，1.6 秒）、`wrench_iron_frame`（铁棒 2+铁螺丝 1→铁框架 1，需 iron_wrench≥3 + iron_hammer≥3，3 秒）、`shear_iron_wire`（铁板 1→铁丝 2，需 iron_shears≥3，2 秒）。每种铁工具至少在一个配方中作为条件出现；工具作为条件不被配方消耗，只在周期开始时各扣 1 点耐久，缺任意工具/工具耐久为 0 时整轮不启动，不扣铁板/铁棒等输入。
- **兼容性**：旧 `smelter`、`workshop`、`furnace`、`smeltery` 配方、既有 5 种工具、全部存档结构与 schema v2 保持不变；只有 `S1.2` 的测试夹具把自定义 `iron_hammer` 改名为 `test_iron_hammer`，避免与新的内置工具 ID 重复。新增的六种零件为后续机器/任务预留，当前不加入既有蒸汽机器成本。
- **验证**：新增 `IronToolGroupTest`（3 项：由空新档加测试资源准备好青铜时代工作台，依次制作六把铁工具并检查 tier 3/128 耐久/每个工具族至少被一个配方要求；六种板材/棒材/零件配方的输入、输出、时代与工具条件；缺双工具、缺一工具与铁锯耐久为 0 时均等待且不扣铁板/工具耐久，补全工具后各扣 1 耐久产出铁齿轮）。`ContentCatalogTest`/`GameApiTest` 更新为 45 资源/19 行动/12 设备/28 设备配方/26 制作配方/11 工具；完整测试共 **67** 项全部通过。无头 Chrome 真实新档检查 45 项材料库（含 5 种铁零件）、26 张制作卡（六种铁工具与六个工具条件零件均在青铜时代解锁）；fixture 设为青铜时代并有工作台 + 铁锯/铁锉（128/128），验证未持铁锤的“锤锻铁板”显示工具未备且无开始按钮、“锯制铁齿轮”有开始按钮并显示两个绿色工具条件、制作铁锤卡可开始、工具带显示铁锯 128/128，1440/1024 无横向溢出。

### S1.10（已完成）

- **决策**：第 11 轮未收到额外人工确认，按恢复面板既定默认推进：**D1=A** 保留三章与全部时代/内容 ID；**D3 采用任务允许的低风险变体**——旧 `kiln/smelter/workshop` 保留、明确标为旧线，不从主线里程碑要求，不隐藏旧线。若之后选择 D1=B 或隐藏旧线，需要另行做迁移设计；当前无需 schema 变更。
- **青铜收束**：`bronze_age` 名称改为「铸出第一炉青铜」，描述改为“建起冶炼炉并铸出四块青铜锭，完成荒野手作的收束”；要求从 `BuildingCount("workshop",1)` 改为 `BuildingCount("smeltery",1)` + `LifetimeProduced("bronze_ingot",4)`。旧 workshop 不能单独满足新里程碑（仍可用旧线熔合青铜，但不计入收束）；通过 `melt_copper_ore`×3 / `melt_tin_ore`×1 / `alloy_bronze`×1 / `cast_bronze_clay`×1 的新主线可得到 4 青铜锭并 claim 到 `bronze`。steam 阶段里程碑未改。`frontier` 与 `bronze` 的时代摘要更新为新主线叙述，ID/名称不变。
- **旧线标记**：`BuildingDef` 追加可选第 9 分量 `boolean legacy`（旧 7/8 参数构造器默认 false，所有现有调用保持兼容）；`kiln`、`smelter`、`workshop` 为 true，描述开头加“旧线”，`workshop` 不再自称进入青铜的必要条件；其余建筑为 false。`/api/catalog` 自动多出 `legacy` 布尔字段（非存档字段）。工坊页对 legacy 建筑显示虚线「旧线」标签和说明条“为旧存档保留的简化产线，不再计入青铜收束；新主线请走熔炉、焦炉、勘探、铁制工具与冶炼炉”。旧线配方与 ID 全部保留，旧线青铜工坊仍负责后期青铜板/齿轮/管道的旧生产路线。
- **引导**：新档第三步改为「走向青铜收束」：用工具采集、砌熔炉与研钵、烧砖搭焦炉、备好熔岩/铜锡/铁工具，在冶炼炉中合金并浇铸 4 块青铜锭，再领取「铸出第一炉青铜」；行动页提示与玩法说明同步，右栏/时代页从目录静态渲染新名称与两条条件。
- **验证**：新增 `BronzeClosureTest`（3 项：里程碑精确要求与旧线不满足；新冶炼炉路线的铜 3+锡 1→熔融青铜 4→青铜锭 4 并 claim 进入 bronze；三种旧线建筑 legacy=true 且旧配方仍存在）；`SaveMigrationTest` 新增 v1 旧线存档（`bronze` 时代、炭窑/粗炼炉/青铜工坊实例、已领取 `bronze_age`、资源/累计）经 `LegacySaveV1→v2` 加载且通过当前 `SaveStateValidator` 并 roundtrip，旧 ID 不导致坏档；`GameEngineTest` 的旧里程碑夹具补建冶炼炉。完整测试共 **71** 项全部通过。无头 Chrome 真实新档验证第三步引导、帮助中的 4 块青铜锭/旧线说明、工坊页 3 个「旧线」标签与说明条、旧线名为炭窑/粗炼炉/青铜工坊、冶炼炉不带旧线标签、时代页只显示「冶炼炉×1 + 累计青铜锭×4」；fixture（冶炼炉 + 累计青铜锭 4 + frontier）显示“条件达成”及领取按钮，点击后状态变为 `bronze` 且里程碑已领取；1440/1024 无横向溢出。

### S1.11（已完成）

- **任务模型**：新增 `QuestDef(id, name, icon, description, requiredAge, main, order, requirements, rewards)`，条件复用 `Requirement`（`HaveResource`/`LifetimeProduced`/`BuildingCount`），奖励为资源→整数的 `Map`。`ContentCatalog` 增加 `quests` 与 `findQuest`，builder `.quest(...)`；目录校验任务文本/时代/order、至少一项条件、条件资源/设备/可生产时代，以及奖励资源与数量；校验顺序放在制作配方 earliestProductionOrder 计算之后，因此手工产物（火把、铁齿轮）也能作为任务条件。
- **内置任务书**：11 个任务：6 条主线（`q_first_wood` 伐木3 → `q_workbench` 工作台1 → `q_first_furnace` 熔炉1 → `q_coke_oven` 焦炉1 → `q_smeltery` 冶炼炉1 → `q_bronze` 累计青铜锭4），奖励依次木板2/木棍2/原木4/煤2/熔岩2/青铜板1；5 个可选（研钵1奖励沙砾4、累计沙砾20奖励燧石2、累计火把2奖励杂酚油1、累计青铜斧头1奖励青铜锭1、青铜时代累计铁齿轮1奖励铁板1）。`iron_gear` 可选任务只在青铜时代可见。一个任务仅靠内容数据即可追加，无需修改引擎。
- **引擎与状态**：`GameState` 追加 `Set<String> claimedQuests`（不可变副本）。`GameEngine.isQuestAvailable/isQuestComplete/nextMainQuest/claimQuest`；主线下一步按 order 返回当前时代可见且未领取的第一条。`claimQuest` 对未知任务报 NOT_FOUND、已领取报 ALREADY_CLAIMED、未解锁报 LOCKED、缺条件报 NOT_READY（消息带当前/目标）；领取在 `claimedQuests` 写入 ID，并一次性把奖励加入库存与累计产出（饱和上限），不改变时代。`SaveStateValidator` 检查未知任务与在当前时代未解锁的已领取任务。
- **存档 schema v3**：`SaveGame.CURRENT_SCHEMA_VERSION=3`；新增 `LegacySaveV2` 与 `SaveMigrations.fromV2`（v2 旧信封→补空 `claimedQuests`）；`fromV1` 同步补空集，`JsonFileSaveRepository` 支持 1/2/3 并都写回 v3。`StateResponse` 增加 `claimedQuests`，`CatalogResponse` 增加 `quests`，新增 `POST /api/commands/claim-quest {"questId":"..."}` 与 `GameService.claimQuest`。此前的 schema v2 存档不因新字段被拒。
- **界面**：新增第五个导航页「任务书」；顶部 `#quest-next-banner` 显示下一步主线，主线/可选分区、任务卡显示状态（进行中/条件达成/已领取）、复用条件进度条、一次性奖励 chips、领取按钮。右侧栏新增 `#rail-next-quest`：“下一步 · 主线任务”卡显示当前主线、条件进度；可领取时直接显示按钮。所有任务从 `/api/catalog` 的 `quests` 按数据渲染，无任务 ID 硬编码逻辑。领取成功 toast 显示“已领取「…」奖励：… · 下一步：…”，重复领取被服务端拒绝；领取时代里程碑导致时代变化时 toast 显示“进入「…」！新解锁任务：…”。帮助新增「任务书与下一步」。
- **验证**：新增 `QuestBookTest`（4 项：11 任务 6 主线 +5 可选且奖励有效、下一步、至少两条并行任务且领取后推进下一步；可选任务奖励只发一次与未达成/锁定拦截；纯数据追加任务可用；坏任务未知时代/负 order/未知条件资源/未知奖励资源/空条件被汇总拒绝）。`ContentCatalogTest` 断言 11 任务；`GameApiTest` 断言 catalog 的 quests、state 的 claimedQuests 以及 `claim-quest` 的 NOT_READY/NOT_FOUND；`SaveMigrationTest` 更新当前 v3 roundtrip（含 claimedQuests）并新增 v2→v3 迁移测试；全量 **76** 项测试通过。无头 Chrome 真实新档验证 5 个导航项、任务书 10 张可见任务卡（6 主线+4 可选、均进行中）、第一步任务条件与奖励、右侧下一步卡片、帮助「任务书与下一步」；fixture 领取 `q_first_wood` 后卡片变已领取、奖励木板2进库存/累计、toast 下一步为「搭起工作台」、主线下步与右侧卡同步推进；青铜里程碑 fixture 领取后出现“新解锁任务：可选：锯一只铁齿轮”，进入任务书可见 11 张卡、5 个可选；1440/1024 无横向溢出。

### S1.12（已完成）

- **统一节奏系数**：`ContentCatalog.Builder` 新增 `durationScalePercent`（默认 100，`steamAge(int)` 可在 build 前设置）；在 action/recipe/craftingRecipe/oreSite 入目录时按 `round(base × percent / 100)` 等比缩放周期，缩放发生在目录校验前，矿点 harvestDuration 与行动周期仍一致。`ContentCatalog.steamAge()` 仍为 100% 规则基准；Spring 的 `GameConfiguration.contentCatalog(properties)` 改用 `GameProperties.durationScalePercent()`，`application.yml` 默认 **550**（×5.5）。成本、产出、配方 ID、存档字段一律未改；旧 schema v3 存档可直接读（周期变长不会让旧进度越界）。
- **可复现模拟器**：`game-core/src/test/java/.../balance/StoneAgeBalanceSimulator.java` 仅通过 `GameEngine.selectAction/selectCrafting/build/setMachineRecipe/setMachineEnabled/advance/claimQuest/claimMilestone` 推进，不写库存、不伪造时间。自动领取可达任务（主线优先）并把奖励计入正常库存/累计；每个设备批次后暂停，避免后续误耗。统计首次事件、忙时、最长单次推进、最少可见未领任务/里程碑目标。三种策略：积极（63.70 min 到 iron_toolkit，37.20 min 到 bronze_age）、放置（阶段之间各离开 10 分钟×7，共 125.60 min≤8h）、偏科（完全不制作工具/不建焦炉/研钵/探测器，仍 23.13 min 到 bronze）。
- **首轮结果与调参**：调参前 100% 下积极完整首通 11.58 min，远低于 §2 的 45–70 min；×5.5 后完整首通 **63.70 min**，青铜收束 37.20 min；事件落在 4–8 阶段预算或 ±25% 内，早期教程（工作台1.16/燧石镐4.92/研钵6.75 min）快于上限并延续 S1.4–S1.10 的既有实测注记。最长强制等待 44,000ms（8s 基准周期 ×5.5）；开放目标最小 2；手工忙时占 63.5%（40.46/63.70 min，留 36.5% 切换余量），机器合计 30.1% 均非限速瓶颈。铜矿石 75/min vs 15/min（5.00×）、锡矿石47.37 vs15（3.16×）、原木100 vs80（1.25×）、木炭60 vs15（4.00×）均 ≥1.2×；3熔融铜+1熔融锡→4熔融青铜→4锭=1.00× 单位守恒。详见 [S1.12 平衡报告](../balance/stone-age-s1.12.md)。
- **验证**：新增 `StoneAgeBalanceTest`（3 项：积极策略的预算/可复现/时长缩放；放置策略≤8h；偏科无工具到青铜）与 `BalanceDesignConstraintsTest`（1 项：供给/需求比、金属守恒、手工占比≤80%）；`GameApiTest` 断言默认 Spring 配置下 `/api/catalog` 的 `gather_wood` 为16,500ms；全量 **80** 项测试通过。未改变 schema 版本，所有既有迁移/界面测试保持通过；本任务无新 UI 交互，仅服务器周期数值随配置生效（需按 S1.13 做一次 PC 端浏览确认/截图收尾）。

### S1.13（已完成）

- **发布**：v0.2.0 · 石器纵切（S1.1–S1.13）；新增 [CHANGELOG](../../CHANGELOG.md)（新增/变更/迁移/验证/已知边界）与 [发布、迁移与回滚说明](../release/s1-13.md)（配置、v1/v2→v3、升级步骤、旧 jar 回滚边界、坏档恢复、×5.5 节奏回退提醒）。README/概要设计/恢复面板同步；概览升 1.3；界面侧栏显示 `v0.2.0 · 石器纵切`。
- **媒体与验收**：真实新档生成 `docs/images/overview.png`、`quest-book.png`、`workshop.png`；无头 Chrome 1440/1024 核对 5 导航、19 行动卡、10 任务卡（6主线+4可选）、12 建筑卡、3 个旧线标签、冶炼炉蓝图标签、第一里程碑和16.5秒伐木周期，全无横向溢出/控制台错误。最终 `clean package` 80 项测试通过；文档链接/代码围栏/尾随空白校验通过。本提交之后才进入 W1.1，不把地图能力算进 v0.2.0。

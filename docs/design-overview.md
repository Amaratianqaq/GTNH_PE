# 齿轮长阶（Gearbound Idle）概要设计说明

| 项目 | 内容 |
|---|---|
| 文档版本 | 1.4（v0.2.0 发布 + W1.2 世界模型/生成器 + W1.3 schema v4） |
| 编写日期 | 2026-12-17 |
| 当前内容范围 | 荒野手作 → 青铜时代 → 蒸汽时代 → 第一枚蒸汽核心 |
| 技术基线 | Java 21、Spring Boot 3.5.16、原生 HTML/CSS/ES Module、Maven 多模块 |
| 对应代码 | `game-core`、`game-server`、[README](../README.md) |

> 本文描述**当前已实现**的框架与内容。下一阶段的长任务规划（GTNH 石器时代细化、平衡目标、2D 世界地图）仍是草案：见 [荒野手作设计草案](design/stone-age.md)、[GTNH 石器时代基线调研](research/gtnh-stone-age-baseline.md) 与 [任务拆分与恢复面板](plans/wilderness-and-world-map.md)。

## 1. 项目定位与目标

### 1.1 一句话定位

**齿轮长阶**是一款在浏览器里玩的单机放置工业游戏：用梅尔沃放置式的低干扰界面承载“选一项行动/配方后自动循环”的放置体验，用 GTNH 式的多层中间品和套娃产线拉长从手工到蒸汽的推进过程。

### 1.2 本阶段目标

1. 从空仓库搭起可持续开发、可测试、可运行的 Java 项目骨架。
2. 做出一个完整的纵切，而不是只有 CRUD 或 UI 壳：采集 → 烧炭 → 冶炼 → 合金 → 零件 → 蒸汽锅炉 → 蒸汽机 → 蒸汽核心。
3. 目标内容做到蒸汽时代，并把“如何追加下一时代”收敛成数据扩展，而不是修改规则引擎。
4. 在线与离线使用同一套确定性模拟；存档可靠、坏档可恢复。
5. 先验证复杂度与节奏是否有意思，不先投入美术、账号系统或大规模数值表。

### 1.3 本阶段不做

- 多账号、多人、交易、排行榜、云存档。
- 完整的装备、技能树、随机事件、战斗、副本。
- 独立的流体/气体模拟、电力网络、物流机器人、管道拓扑与仓储上限。
- 手机、平板布局与移动端原生壳；本项目只面向 PC 桌面浏览器。正式美术与音效也暂不制作，emoji 只是图标占位符。
- 复刻梅尔沃放置或 GTNH 的任何素材、文本、数值表。两者只作为体验和节奏参考。

## 2. 设计原则

| 原则 | 落地方式 |
|---|---|
| 规则在 Java，界面保持薄 | 所有库存、周期、配方、里程碑和离线计算都在 `game-core`；浏览器只发指令、展示返回的状态。 |
| 一条时间路径 | `GameEngine.advance(state, elapsedMillis)` 是唯一的时间入口；逐秒、离线一次、测试分块都调用它。 |
| 内容是数据 | 引擎不出现具体时代名或具体物品名；时代、资源、设备、配方、里程碑都在 `ContentPack` 中声明。 |
| 确定性与可测 | 引擎不读时钟、不读文件、不用随机数；相同状态 + 相同时长必然得到相同结果。 |
| 先小后大 | 当前是单玩家、单进程、单存档槽、模块化单体；不为了“以后可能多人”提前引入分布式复杂度。 |
| 错误对人友好 | 引擎错误带稳定错误码和中文可读说明；前端展示原因，不静默吞掉无效操作。 |
| 明确的取舍 | 共享库存、无产能上限、蒸汽视作普通资源，都是第一版的刻意简化，并在第 13 节列出。 |

## 3. 总体架构

### 3.1 组件关系

```mermaid
flowchart LR
    subgraph Browser["浏览器（可替换的薄客户端）"]
        UI["index.html / styles.css / app.js"]
    end

    subgraph Server["game-server：Spring Boot 适配层"]
        API["REST 控制器 / DTO 映射"]
        Session["GameService 会话时钟 / 离线结算 / 自动存档"]
        Repo["SaveRepository"]
        FileRepo["JsonFileSaveRepository"]
    end

    subgraph Core["game-core：纯 Java 规则内核（不依赖 Spring）"]
        Engine["GameEngine"]
        Catalog["ContentCatalog 与校验"]
        SteamPack["SteamAgeContentPack"]
        Validator["SaveStateValidator"]
    end

    UI -->|"GET /api/state, /api/catalog<br/>POST /api/commands/*"| API
    API --> Session
    Session -->|"advance(state, elapsed)"| Engine
    Session -->|"读取 / 校验内容"| Catalog
    Session --> Repo
    Repo -.实现.-> FileRepo
    FileRepo --> Disk[("save.json + .bak")]
    Engine --> Catalog
    Catalog --> SteamPack
    Session --> Validator
```

### 3.2 模块职责

| 模块 | 依赖 | 职责 | 不负责 |
|---|---|---|---|
| `game-core` | 仅 Jackson Annotations、JUnit（测试） | 领域模型、内容目录、内容校验、时间推进、指令规则、存档状态校验 | HTTP、数据库、Spring、真实时钟 |
| `game-server` | `game-core`、Spring Web、Jackson | 会话时钟、离线摘要、定时自动存档、JSON 文件仓库、REST 接口、静态资源托管 | 规则计算（委托给内核） |
| `static` 前端 | 无构建工具 | 渲染目录与状态、显示进度插值、表单操作、弹窗、PC 桌面布局与窄窗口折叠 | 权威库存与计时（永远以服务端返回为准） |

选择模块化单体的原因：这是一个单玩家游戏，所有规则在同一个 JVM 内即可原子完成；拆成微服务只会增加时钟、事务、部署和测试的复杂度。`game-core` 不依赖 Spring，使规则可以直接在单元测试或未来的命令行/原生客户端中复用。

### 3.3 一次典型请求

```mermaid
sequenceDiagram
    participant B as 浏览器
    participant C as GameController
    participant S as GameService（synchronized）
    participant E as GameEngine
    participant R as JsonFileSaveRepository

    B->>C: POST /api/commands/build {buildingId:"kiln"}
    C->>S: build("kiln")
    S->>E: advance(state, min(now - lastSimulatedAt, 8h))
    E-->>S: 新状态 + 这段时间的收益
    S->>E: build(state, "kiln")
    E-->>S: 新状态（扣料、新增设备）
    S->>R: save(SaveGame{savedAt=lastSimulatedAt, state})
    R-->>S: 原子写盘成功
    S-->>C: StateResponse
    C-->>B: JSON（HTTP 200）
```

选择行动、建造、换配方、暂停/继续和领取里程碑共用 `GameService.applyCommand(...)`：先结算到当前时刻，再在最新状态上执行规则，最后立即保存。确认离线报告只清空待确认摘要，不改变游戏进度。任何一步抛错都不会返回成功状态。

## 4. 核心领域模型

### 4.1 状态与实例

`GameState` 是一个可完整序列化的不可变 record：

| 字段 | 类型 | 含义 |
|---|---|---|
| `ageId` | String | 当前时代 ID；初始为内容目录中 `order = 0` 的时代 |
| `activeActionId` | String? | 当前唯一的手工行动；未选择时为 `null` |
| `actionProgressMillis` | long | 当前行动周期进度，`0 ≤ p < duration` |
| `activeCraftingId` | String? | 当前制作任务所属的制作配方；未选择时为 `null` |
| `craftingProgressMillis` | long | 制作周期进度；`0` 表示当前没有已预扣原料的周期，`>0` 表示本周期原料/工具耐久已扣除 |
| `toolDurability` | Map<String, Long> | 已拥有工具的剩余耐久；无键表示未拥有，`0` 表示已拥有但损坏 |
| `resources` | Map<String, Long> | 当前库存；引擎会移除数量为 0 的键 |
| `lifetimeProduced` | Map<String, Long> | 从行动/制作配方/设备配方累计入库的数量（不因建造扣减） |
| `machines` | List<MachineState> | 已建成设备实例，按建造顺序排列 |
| `claimedMilestones` | Set<String> | 已领取的里程碑 ID |

`MachineState` 保存：实例 ID（如 `smelter#1`）、`buildingId`、当前 `recipeId`（里程碑建筑可为 `null`）、`enabled`、`active`、`progressMillis`。

- `enabled = false` 表示暂停；如果暂停时 `active = true`，本周期已扣的投入和进度会保留，继续后接着跑。
- `active = true` 表示本周期输入已在周期开始时扣除、正在等待完成。
- 只有配方建筑才有 `active` 进度；`steam_engine` 是没有配方的时代建筑。
- 制作任务没有额外的 active 布尔字段：选中的配方 + `craftingProgressMillis` 一起说明“未启动/等待中”或“本周期已扣料正在推进”。选配方/新建配方边界时进度为 0、不预留原料；`advance` 成功启动周期后返回的状态进度必为正。

### 4.2 内容定义

| 定义 | 关键字段 | 说明 |
|---|---|---|
| `AgeDef` | `order, id, name, icon, summary` | 线性时代；`order` 从 0 连续递增 |
| `ResourceDef` | `id, name, icon, category, description` | 材料库与所有配方引用的资源 |
| `GatherActionDef` | `requiredAge, durationMillis, outputs, toolRequirements[]` | 无原料输入、单次产出；同一时间只能选中一项；可选工具要求在每个周期开始时扣耐久 |
| `BuildingDef` | `requiredAge, maxCount, cost, blueprintId?, legacy?` | 可建多台的设备类型、一次性时代建筑或引用 2D 多块蓝图的设备；`legacy=true` 为旧存档保留并明确标为“旧线”，不计入当前主线收束 |
| `RecipeDef` | `buildingId, requiredAge, durationMillis, inputs, outputs, reusableInputs[]` | 绑定到设备类型；`reusableInputs` 为需持有但不消耗的模具/容器（默认空，兼容旧配方） |
| `MilestoneDef` | `requiredAge, advancesToAge?, requirements[]` | 可领取条件；`advancesToAge` 非空时推进到下一个时代 |
| `QuestDef` | `requiredAge, main, order, requirements[], rewards{}` | 任务书条目；复用 `Requirement` 条件，主线/可选标记，一次性资源奖励；领取状态存于 `GameState.claimedQuests` |
| `Requirement`（sealed） | `HaveResource` / `LifetimeProduced` / `BuildingCount` | 里程碑与任务条件；按类型求值并可序列化到前端 |
| `ToolDef` / `ToolRequirement` | `family, tier, maxDurability, repairCost` / `family, minTier` | 工具静态定义、一次修满的成本，以及配方/行动对某类工具的最低等级要求 |
| `CraftingStationDef` / `CraftingRecipeDef` | `requiredAge, requiredBuildingId?` / `stationId, durationMillis, inputs, outputs, toolRequirements[], toolOutputs[]` | 制作站与带时间、工具条件/工具产出的制作配方；资源与工具产出至少一项非空 |
| `StructureBlueprintDef` | `width, height, rows, legend, controllerX/Y, allowRotation, allowWallSharing` | 2D 多方块占位蓝图元数据；世界层 W1.8 负责最终校验/实例化 |
| `OreSiteDef` | `resourceId, siteType, yieldPerHarvest, harvestDurationMillis, toolRequirements[], guaranteedInStartingArea, harvestActionId` | 可复用矿点定义：露头/小矿/矿脉；产出/周期/工具要求必须与 `harvestActionId` 对应的采集行动一致 |

`ContentCatalog` 是经校验的只读目录，提供 `isUnlocked(requiredAge, currentAge)` 与按设备查配方等查询。解锁判断只比较时代 `order`，没有任何具体时代名分支。

S1.1 加入了上述静态定义与校验，S1.2 启用了制作任务、工具条件与 v2 存档，S1.3 启用耐久与修理，**S1.4 至 S1.11 已把起手链、首套工具、熔炉/研钵/土层材料、焦炉/联产/火把、矿点/矿物探测器、抽象冶炼炉的熔化/合金/浇铸与 3×3 冶炼炉蓝图/青铜铸件、铁制工具组与工具条件零件、青铜收束/旧线标识及 11 个任务书条目接入内置内容**：`/api/catalog` 的 `tools`、`craftingStations`、`craftingRecipes`、`structureBlueprints`、`oreSites`、`quests` 均已填充。S1.11 因 `claimedQuests` 将存档升为 schema v3。其余 GTNH 石器内容与平衡仍由后续任务处理。设计决定见 [ADR 0001](adr/0001-stone-age-content-model.md)。

### 4.3 关键不变量

- 任何时刻至多一项手工行动、一个当前制作任务；只有已获得可用工具（若行动有要求）的手工行动、已启动的制作周期和 `enabled && active` 的设备会推进周期。
- 配方输入在周期**开始**时扣除，输出在周期**结束**时加入库存与累计产出；不会凭空出现中间态材料。制作配方的工具不被消耗，但在周期开始时每种所需工具各减少 1 耐久。
- 工具选择确定且保守：先选满足等级的最低 `tier`，同 tier 选当前耐久最低者，再按 ID 字典序；耐久为 0 的工具仍保留但不再可用，本周期已经使用它启动时仍会完成。
- 同一时刻争用共享工具/原料时，优先级固定为 **制作任务 → 采集行动 → 自动设备**；设备之间仍按 `machines` 实例顺序贪心。采集行动缺工具、制作缺工具/原料时停在进度 0 等待，不消耗任何东西。
- 工具耐久为 0 时仍保留在 `toolDurability` 中表示“已拥有但损坏”；`repairTool` 按 `ToolDef.repairCost` 扣一次资源并补满，满耐久修理是无操作，不占制作槽也不重置当前进度。
- 制作配方可以用 `toolOutputs` 产出工具：完成时该工具获得/恢复到 `maxDurability`，已经满耐久时不产生新的增益；工具获得写入 `AdvanceOutcome.gains`（键为工具 ID），因此离线报告也能显示工具名与图标。`lifetimeProduced` 仍只统计资源。
- `OreSiteDef` 只是可复用的确定性地表矿点定义：当前无地图阶段用 `harvestActionId` 指向的现有 `GatherActionDef` 开采（铜/锡露头为无工具保底来源；探测器解锁小矿与需探测器+镐的浅层矿脉）；定义与行动的产量、周期、工具要求必须一致，未来 W 轨地图生成/矿点实体直接复用，不引入第二套数值。
- `RecipeDef.reusableInputs`（需持有但不消耗）与普通 `inputs` 分开：设备启动前同时检查两组，只扣普通输入；模具缺失/熔岩缺失/金属不足时整轮不启动、不扣任何输入；同一资源不能同时出现在两组。黏土锭模是普通消耗输入，石质锭模是 `reusableInputs`。熔融金属按整数资源单位记账，不建流体管网。
- 没有输入的配方（例如水井抽水）在 `enabled` 时自动启动并循环。
- 多台设备争用同一原料时，按 `machines` 列表（即建造）顺序贪心分配。
- 库存与累计产出使用饱和加法，上限为 `GameState.MAX_STOCK = 9e15`，长时间挂机不会溢出成负数。
- 每台设备的类型数量不得超过 `BuildingDef.maxCount`；未解锁时代的内容不能选、不能建、不能换入配方。

## 5. 时间推进与离线结算

### 5.1 为什么引擎不读时钟

`GameEngine` 不接受 `Instant` 或 `Clock`，只接受 `elapsedMillis`。这样：

- 同一套规则可直接用于在线逐秒、离线补齐和单元测试；
- 测试可推进数小时而无需真的等待；
- 不会出现“渲染层自己算了一份时间，和存档里不一致”的问题。

真实时间只存在于服务端 `GameService`：`lastSimulatedAtEpochMillis` 是“已经模拟到的时刻”。`Clock` 作为 Bean 注入，测试可替换为可推进的假时钟。

### 5.2 推进算法（事件驱动，不是假定时轮询）

`advance(state, elapsedMillis)` 的循环可以概括为：

```text
remaining := elapsed
while remaining > 0:
    if 有选中的制作配方 且 craftingProgress == 0:
        若原料足够且每条工具要求都能找到可用工具：
            扣除原料与每种工具各 1 点耐久，本周期进入“已启动”
    if 有选中的采集行动 且 actionProgress == 0:
        若没有工具要求或能找到所有要求的可用工具：
            每种工具各扣 1 点耐久，本周期进入“已启动”
    按实例顺序，为所有 enabled、未 active、有配方且原料足够的设备：
        扣除输入，active := true，progress := 0

    dt := 距离下一次“行动、制作或设备完成”的最短时间（没有可推进对象则退出）
    step := min(dt, remaining)
    推进已启动的手工行动、已启动的制作周期与所有 enabled && active 设备的 progress += step
    remaining -= step
    if step < dt: 退出

    对恰好在本时刻完成的周期：
        行动：产出入库，行动进度归零（下一次 while 顶部再尝试扣下一周期的工具耐久）
        制作：产出入库，制作进度归零（下一次 while 顶部再尝试扣下一周期原料/工具）
        设备：产出入库，active := false，progress := 0
    // 下一轮 while 顶部按“制作 → 采集 → 设备”顺序尝试启动
```

几个重要细节：

1. **只在事件时刻启动新周期**。一周期原料的扣除与前一周期完成在同一逻辑时刻处理；没有可完成对象时直接退出，不做无意义的空转。
2. **输入在开始时扣除**。被扣除的投入属于正在进行的周期，因此暂停时保留、换配方时放弃。
3. **设备顺序确定**。同一时刻有多台设备可启动时，按状态中的实例列表顺序分配，重复模拟必然得到同一结果。
4. **分块等价**。一次性推进 T 毫秒，与任意按毫秒分块累计推进 T 毫秒，最终 `GameState` 与总收益一致。`GameEngineTest#oneLargeAdvanceAndManySmallAdvancesReachTheSameState` 用一次 600 秒与 600 次 1 秒对比锁定这一性质。
5. **边界处的“下一周期”**。如果推进恰好在周期完成边界结束，新周期会在下一次推进开始时才扣料；如果推进还没结束，则立即继续。这个选择让分块边界不影响结果。
6. **制作优先级与工具**。制作任务在每轮尝试启动时先于设备扣共享原料；工具按等级/耐久/ID 规则确定性选择，周期开始扣 1 耐久。`CraftingEngineTest` 用一次/分块对比、缺工具/缺料、优先级与耐久耗尽场景锁定这些性质。
7. **采集工具与损坏等待**。采集行动的工具要求与制作使用同一选择规则；缺工具时行动进度保持 0，不产出也不扣工具，修复后的下一次推进自动继续。`ToolDurabilityEngineTest` 覆盖采集磨损/损坏停止、等待后修理、切换行动不退款、制作先于采集争用工具及含采集工具的分块等价。

该算法按“完成的周期数”工作。当前规模的挂机上限是 8 小时、设备最多 12 台、周期最短 2 秒，一次补齐最多产生数万级事件，足够轻量。若后续开放更多设备或更长离线时长，可在不改变 `GameService` 契约的前提下把循环替换为按资源瓶颈跳转的实现。

### 5.3 真实时间如何变成游戏时间

`GameService` 的行为约定：

- `GET /api/state`、所有玩家指令都会先调用 `tickLocked(now)`。
- `tickLocked` 计算 `away = now - lastSimulatedAt`、`credited = min(away, offlineCapMillis)`，调用 `engine.advance(state, credited)`，随后把 `lastSimulatedAt` 置为 `now`。
- 若 `away > credited`，超过上限的那段时长被丢弃，并在离线报告中明确显示“未计入”的时长。
- 定时自动存档（默认每 15 秒）**只写盘，不推进时间**。这样即使页面已关但服务仍开着，最后一次请求到下次打开页面之间的时间也按同一离线上限计算，不会因为后台定时器而绕过上限。
- 正常关闭（`@PreDestroy`）会结算到当前时刻并保存；进程被强杀时则从最近一次成功写盘继续。
- 系统时钟回拨（`now <= lastSimulatedAt`）不会倒扣进度或重复结算；读档时若存档时间晚于系统时钟，会把离线起点钳到当前时间。

### 5.4 离线报告

离线报告是有序的简要结算，不持久化到存档，而是保存在会话内存中，随 `GET /api/state` 返回，直到前端调用确认命令：

```json
{
  "awayMillis": 32400000,
  "creditedMillis": 28800000,
  "skippedMillis": 3600000,
  "capped": true,
  "gains": { "iron_ore": 3600, "steam_core": 23 }
}
```

- 只有 `away` 达到阈值（默认 30 秒）**且本次确实有资源入库**才显示“欢迎回来”，避免刚打开空白新档、还没选行动就被空报告打断。
- 离线效率固定为 100%，当前不做等级/道具折扣。
- 多次离线报告在用户确认前合并，`gains` 合并求和；`capped` 取逻辑或，`away/credited/skipped` 累加。
- 前端展示实际离开时长、计入时长、被丢弃时长和每种入库资源；确认后弹窗关闭、服务端报告清空。
- 玩家在线时每秒同步也会推进游戏，所以弹窗开着时后台状态仍在前进；报告只描述“回到页面那一刻”的离线部分。

示意截图（测试存档，离开 9 小时，结算 8 小时，1 小时未计入）：

![离线结算弹窗](images/offline-report.png)

## 6. 内容驱动的蒸汽时代

### 6.1 内容目录校验

`ContentCatalog.Builder.build()` 在应用启动即一次性汇总检查，失败抛 `ContentValidationException`（列出全部问题），不会等到玩家中途踩到坏配方。检查包括：

- 时代 `order` 必须从 0 开始连续、不重复；每个非初始时代恰好有一个里程碑推进到它；该里程碑的 `requiredAge` 必须是紧邻的前一个时代，不能跳级或回退。
- 所有资源、设备、配方、条件引用的 ID 都必须存在；数量、周期必须为正。
- 配方的 `requiredAge` 不能早于其设备；配方输出不能为空；行动输出不能为空。
- 里程碑条件引用的资源必须有产出途径，且最早产出时代不能晚于里程碑所处时代；条件引用的设备必须已在该时代解锁。
- 每个时代至少有内容目录级别的元数据；名称/图标/描述等展示字段不得为空。

规则的具体实现位于 `game-core/.../content/ContentCatalog.java` 与 `ContentValidationException.java`。

### 6.2 当前内容包的推进链

```mermaid
flowchart TD
    A["徒手采集与起手链<br/>原木/沙砾/黏土/沙/石块/铜锡矿石/煤/熔岩"] --> F["工作台、熔炉、研钵、焦炉、勘探与铁制工具<br/>砖/焦炉砖、木炭+杂酚油、焦煤、矿点与铁零件"]
    F --> S["冶炼炉：1 矿石→1 熔融金属（不翻倍）<br/>熔融铜 3 + 熔融锡 1 → 熔融青铜 4"]
    S --> B["锭模/铸件模浇铸<br/>4 块青铜锭或青铜头部铸件"]
    B --> G1["领取里程碑「铸出第一炉青铜」<br/>冶炼炉×1 + 累计青铜锭×4"]
    G1 --> BA["青铜时代<br/>解锁：开采·铁、铁冶炼、铁板、锅炉/锻锤/蒸汽机"]
    BA --> I["铁制工具组与工具条件零件<br/>铁板/铁棒/铁齿轮/铁螺丝/铁丝/铁框架"]
    I --> ST["手压水井：清水<br/>蒸汽锅炉：木炭 + 清水 → 蒸汽"]
    I --> E["蒸汽机<br/>4 铁板 + 2 青铜齿轮 + 3 青铜管 + 4 蒸汽"]
    ST --> E
    OLD["旧线：炭窑 / 粗炼炉 / 青铜工坊"] -. 旧存档保留与旧线零件 .-> E
    E --> G2["领取里程碑「点燃蒸汽篇」"]
    G2 --> SA["蒸汽时代<br/>解锁配方「组装蒸汽核心」"]
    SA --> CORE["蒸汽锻锤：铁板 + 青铜齿轮 + 蒸汽 → 蒸汽核心"]
    CORE --> G3["领取终章里程碑「第一枚蒸汽核心」"]
```

实际数值以 `SteamAgeContentPack.java` 为唯一来源；下表只说明每类设备在流程中的职责，不复制全部数值，避免文档与代码双维护。

| 设备 | 可建数 | 解锁时代 | 作用与可选配方 |
|---|---:|---|---|
| 工作台 `workbench` | 1 | 荒野手作 | 制作站建筑（无自动配方）；建成后解锁木制/燧石工具与更快劈板配方 |
| 熔炉 `furnace` | 2 | 荒野手作 | 以原木为燃料：2 铜矿石→铜锭、2 锡矿石→锡锭（5 秒）；2 黏土+1 沙→2 砖（3 秒）；2 黏土+1 沙+1 沙砾→1 焦炉砖（4 秒）；燃料不足整轮停机 |
| 研钵 `mortar` | 1 | 荒野手作 | 2 沙砾→1 燧石（1.5 秒），对比徒手 3:1 的 `knap_flint` |
| 焦炉 `coke_oven` | 2 | 荒野手作 | 引用 `coke_oven_blueprint` 3×3 空心蓝图；4 原木→3 木炭+1 杂酚油、2 煤→1 焦煤（各 6 秒）；当前为抽象设备，真实多方块摆放待 W1.8 |
| 冶炼炉 `smeltery` | 1 | 荒野手作 | 抽象设备入口，引用 `smeltery_blueprint` 3×3 蓝图（炉体/控制器/熔岩容器/排液口/浇注台，中心空气）：熔岩燃料；铜/锡矿石 1→熔融金属 1（不翻倍）；熔融铜 3+熔融锡 1+熔岩 1→熔融青铜 4；黏土模一次性/石质模 `reusableInputs` 浇铸青铜锭 4；熔融青铜 2+黏土斧/镐头模→青铜头部铸件 1（一次性模） |
| 炭窑 `kiln`（旧线） | 2 | 荒野手作 | 旧线：原木 → 木炭；为旧存档保留，新主线可用焦炉替代 |
| 粗炼炉 `smelter`（旧线） | 2 | 荒野手作 | 旧线：铜锭、锡锭、青铜锭；青铜时代追加铁锭；新主线可用熔炉/冶炼炉 |
| 青铜工坊 `workshop`（旧线） | 2 | 荒野手作（材料昂贵） | 旧线：青铜板/齿轮/管道；青铜时代追加铁板；不再计入青铜收束（后期旧线零件产出仍保留） |
| 手压水井 `water_well` | 1 | 荒野手作 | 无输入持续产清水，可完全离线运行 |
| 蒸汽锅炉 `steam_boiler` | 2 | 青铜时代 | 木炭 + 清水 → 蒸汽 |
| 蒸汽锻锤 `steam_forge` | 2 | 青铜时代 | 用蒸汽更高效地生产青铜板/铁板；蒸汽时代追加蒸汽核心 |
| 蒸汽机 `steam_engine` | 1 | 青铜时代 | 无配方的时代建筑，建成后满足进入蒸汽时代的条件 |

19 项手工行动中，18 项在初始时代解锁：徒手「伐木 / 挖取沙砾 / 取沙 / 挖取黏土 / 采集纤维 / 采石 / 拾矿·铜 / 拾矿·锡 / 舀取熔岩」，以及需要斧/镐/矿物探测器的更快行动、采煤、铜锡探测与浅层矿脉开采（缺工具时等待）；「开采·铁」在青铜时代解锁。共 45 种资源（其中 `steam_core` 为当前版本终章产物）、11 种工具（斧/镐/探测器 + 6 种铁制工具）、2 个制作站、26 个制作配方、28 个设备配方、2 张结构蓝图与 6 处矿点。起手链为 沙砾 → 打制燧石（3:1）、原木 → 木板 → 木棍 → 工作台 → 木/燧石工具；土层线为 沙/黏土 → 熔炉（木材燃料）→ 铜锡锭、砖、焦炉砖，以及 研钵 2 沙砾 → 1 燧石；焦炉线为 原木 → 木炭+杂酚油、煤 → 焦煤，杂酚油+木棍+纤维 → 火把；勘探线为 工作台 → 矿物探测器 → 富铜/富锡小矿与需要任意镐的浅层矿脉，铜/锡露头从新档起无工具可采；冶炼线为 熔岩 + 铜/锡矿石 → 熔融金属（1:1）→ 3 熔融铜+1 熔融锡 → 4 熔融青铜 → 锭模浇铸成 4 青铜锭（黏土模消耗/石模持有不消耗），或 2 熔融青铜+一次性黏土斧/镐头模 → 青铜斧头/镐头铸件；铁制工具线为 6 种 tier3/128 耐久铁工具分别作为锤锻铁板、锉制铁棒、锯制铁齿轮、攻制铁螺丝、组装铁框架、剪制铁丝的工具条件（部分配方同时需要两种工具/已加工零件）。`kiln`/`smelter`/`workshop` 的 `legacy=true`，是明确标记的旧线；其它建筑为 false。

### 6.3 里程碑而不是硬编码晋级

推进时代只能通过 `claimMilestone`：

1. 里程碑已解锁（`requiredAge` 不晚于当前时代）且尚未领取；
2. 所有 `requirements` 满足（当前库存、累计产出或设备数量）；
3. 领取后写入 `claimedMilestones`；若 `advancesToAge` 非空且目标时代更晚，则同时把 `ageId` 推进到目标时代。

这带来两个好处：晋级对玩家是明确、可预期的事件；引擎不需要知道“青铜时代之后是什么”，只按里程碑里的 `advancesToAge` 走。

当前三个里程碑：

- `bronze_age`「铸出第一炉青铜」：`BuildingCount(smeltery, 1)` 且 `LifetimeProduced(bronze_ingot, 4)`，推进到 `bronze`；旧线 bronze 工坊不再计入。
- `steam_age`「点燃蒸汽篇」：`BuildingCount(steam_engine, 1)`，推进到 `steam`。
- `first_steam_core`「第一枚蒸汽核心」：`LifetimeProduced(steam_core, 1)`，不改变时代，作为当前内容包终章目标。

## 7. 扩展接口：如何追加下一时代

### 7.1 追加内容包不需要改引擎

仓库已经用测试证明了这条路径：`FutureAgeExtensionTest` 只追加一个 `ElectricPack`（新增 `AgeDef(order=3)`、资源 `torque`、设备 `electric_motor`、配方 `generate_torque`、里程碑 `electric_age`），没有修改 `GameEngine`，即可在已有蒸汽进度上领取里程碑、进入“电力时代”、建造设备并产出资源。

下一时代内容包的骨架：

```java
public final class ElectricAgePack implements ContentPack {
    @Override
    public void register(ContentCatalog.Builder b) {
        b.age(new AgeDef(3, "electric", "电力时代", "⚡", "……"));
        b.resource(new ResourceDef("torque", "扭矩", "🌀", "relic", "……"));
        b.building(new BuildingDef("electric_motor", "电动机", "⚙️",
                "……", "electric", 1, Map.of("bronze_ingot", 2)));
        b.recipe(new RecipeDef("generate_torque", "electric_motor", "输出扭矩",
                "……", "electric", 2_000, Map.of(), Map.of("torque", 1)));
        b.milestone(new MilestoneDef("electric_age", "合上电闸", "⚡",
                "……", "steam", "electric",
                List.of(new Requirement.LifetimeProduced("steam_core", 1))));
    }
}
```

合成到运行目录（`GameConfiguration#contentCatalog()`）时从单个包切换为多个包：

```java
return ContentCatalog.from("steam-age/1+electric-age/1",
        List.of(new SteamAgeContentPack(), new ElectricAgePack()));
```

然后：

1. 给每个新定义填正确的 `requiredAge`（必须是已定义的时代）。
2. 确保每个非初始时代 **恰好** 有一个里程碑指向它，且里程碑的 `requiredAge` 是紧邻的前一个时代。
3. 若新里程碑的要求资源/设备是新增的，保证它们能在该时代或更早被生产/解锁；`ContentCatalog` 会主动检查这类死锁。
4. 补测试并运行 `mvn test`。`FutureAgeExtensionTest` 可作为模板。

### 7.2 引擎与存档为什么不用动

- `GameEngine` 不含具体时代/资源枚举；所有查找来自 `ContentCatalog`。
- 解锁只看 `AgeDef.order`。
- 前端从 `/api/catalog` 渲染全部列表；新 ID 自动出现，不需要为新时代写页面分支。可选的视觉强调通过在 CSS 中追加 `.age-electric { --age-color: …; }` 实现，未定义时自动沿用黄铜色。
- 存档只保存 ID 与数值；新增 ID 不改变旧存档的已有部分。追加内容后旧档只要所有已有 ID 仍在目录中即可继续读取。

### 7.3 需要引擎配合的扩展

| 想加入的东西 | 需要改的地方 |
|---|---|
| 新的里程碑条件（例如“建成的设备总等级 ≥ N”“拥有某种物品的某件装备”） | 在 sealed `Requirement` 中加子类型和 `@JsonSubTypes`，在 `GameEngine` 的求值 switch 与 `SaveStateValidator` 加对应分支 |
| 随机产出、暴击、技能等级 | 引擎目前完全确定；需在内容定义与 `advance` 加入随机源/等级状态，并同步迁移存档 schema |
| 实际流体/蒸汽管网、每台设备自己的输入/输出仓 | 扩展 `MachineState` 并替换共享库存的扣料/入库逻辑；这属于模型升级，不是纯内容追加 |
| 通过“消耗资源解锁配方”而不是按时代解锁 | 引入解锁集合/研究状态，扩 `RecipeDef` 的解锁条件与状态校验 |
| 删除或重命名已有内容 ID | 必须提供存档迁移或兼容别名；否则读档校验会拒绝并隔离旧档 |

### 7.4 存档兼容规则

- 追加内容、追加可选展示字段：保持当前 `schemaVersion = 4` 即可；旧档迁移到 v4 后仅凭既有 ID 继续读取。
- 修改状态结构、条件语义或删除/重命名 ID：提升 `SaveGame.CURRENT_SCHEMA_VERSION`，先实现迁移，再交给 `SaveStateValidator`。
- 已实现 v1→v2→v3→v4 链式迁移：`JsonFileSaveRepository` 按 `schemaVersion` 分流，v1 读入 `LegacySaveV1`，v2 读入 `LegacySaveV2`，v3 读入 `LegacySaveV3`；`SaveMigrations.fromV1/fromV2/fromV3` 最后都补默认确定性世界（默认种子20261217，出生点80,80，访问区块2:2）并写回 v4。未知版本仍被拒绝并走坏档隔离。`SaveGame.world` 是 `GameState` 的兄弟字段；`GameState`/`GameEngine` 仍是 v3 卡片状态不变。

- `SaveGame.contentVersion` 仅记录写出时的内容版本，读档时以“当前目录 + 状态校验”为准，不要求字符串完全相等。

### 7.5 S1.12 节奏旋钮

`ContentCatalog.Builder.durationScalePercent` 在登记时等比缩放 `GatherActionDef`、`RecipeDef`、`CraftingRecipeDef`、`OreSiteDef` 的周期，缩放发生于目录校验前（矿点与行动仍一致）；`ContentCatalog.steamAge(int)` 是内置目录入口，`steamAge()` 等价于 100% 基准。服务器由 `gearbound.duration-scale-percent` 控制，默认 **550**（实际周期 = `round(基础×5.5)`），成本/产出/比例/存档结构不变。`StoneAgeBalanceSimulator` 用同一目录运行积极、放置、偏科三种策略，结果见 [S1.12 平衡报告](balance/stone-age-s1.12.md)。前端从 `/api/catalog` 收到的所有 `durationMillis` 已是缩放后的实际值，进度插值不需要额外换算。

### 7.6 W1.2/W1.3 世界模型（core 已落地，尚无 REST/Canvas）

- `WorldGeometry`：tile 32 逻辑像素、区块32×32、5×5区块=160×160、出生点(80,80)、默认种子20261217。
- `WorldTile`：草/水/沙/沙砾/黏土/石/树/铜露头/锡露头/熔岩，带颜色、可走性、resourceId/harvestActionId（后续地图采集复用现有行动）。
- `WorldState`：`seed, playerX, playerY, visitedChunks, tileOverrides, worldTicks`；`tileAt` 先看覆盖再看纯函数生成；`withPlayer`/`withOverride` 返回不可变副本。
- `WorldGenerator`：seed+坐标纯函数（连续值噪声）；出生区块清空区保底水/沙/黏土/沙砾/石/树/铜/锡/熔岩且可从出生点步行靠近；出生区外的十字 GRASS 走廊避免种子随机封死探索；邻区块高度/湿度连续。`WorldGeneratorTest` 4 项（含100 seeds）与 `WorldStateValidatorTest` 2 项。
- `SaveGame.world` 持久化与 `GameService` 持有；`WorldStateValidator` 校验边界/键格式/未知瓦片/负 worldTicks。尚无 `GET /api/world`、移动、Canvas、真实多方块、容器、怪物（W1.4 及之后）。

## 8. HTTP 接口设计

接口均以 `/api` 为前缀，返回 JSON。浏览器端不需要知道规则，只需读取目录和状态、发送命令。

### 8.1 查询

| 方法 | 路径 | 响应 |
|---|---|---|
| GET | `/api/catalog` | `CatalogResponse`：`contentVersion`、`saveSchemaVersion`、`tickMillis`、`offlineCapSeconds`、`offlineReportThresholdSeconds`、`initialAgeId` 以及十一类定义列表；内置目录含 11 工具、2 制作站、26 制作配方、2 张 3×3 结构蓝图（焦炉/冶炼炉）与 6 处矿点定义；设备配方另有可选 `reusableInputs`（旧配方默认空），建筑有可选 `legacy`（旧7/8参数构造器默认 false） |
| GET | `/api/state` | `StateResponse`：当前状态动态字段 + `serverTimeEpochMillis` + `lastSimulatedAtEpochMillis` + 可选 `offlineReport` |

`StateResponse` 的简化示例：

```json
{
  "ageId": "bronze",
  "activeActionId": "gather_iron",
  "actionProgressMillis": 3200,
  "activeCraftingId": null,
  "craftingProgressMillis": 0,
  "toolDurability": {},
  "resources": { "wood": 36, "charcoal": 11, "iron_ore": 18 },
  "lifetimeProduced": { "wood": 180, "charcoal": 90, "iron_ore": 18 },
  "machines": [
    {
      "id": "kiln#1",
      "buildingId": "kiln",
      "recipeId": "charcoal",
      "enabled": true,
      "active": true,
      "progressMillis": 2500
    }
  ],
  "claimedMilestones": ["bronze_age"],
  "serverTimeEpochMillis": 1797511001796,
  "lastSimulatedAtEpochMillis": 1797511001796,
  "offlineReport": null
}
```

### 8.2 命令

| 方法 | 路径 | 请求体 | 成功结果 |
|---|---|---|---|
| POST | `/api/commands/select-action` | `{"actionId":"gather_wood"}` | 选中行动；若与当前相同则不重置进度 |
| POST | `/api/commands/select-crafting` | `{"recipeId":"knap_flint"}` | 选中制作站配方；条件检查通过则进入当前制作任务，切换会重置制作进度 |
| POST | `/api/commands/stop-crafting` | 无（或 `{}`） | 停止当前制作任务；当前周期已扣投入不退回 |
| POST | `/api/commands/repair-tool` | `{"toolId":"flint_axe"}` | 按 `ToolDef.repairCost` 扣资源并把已拥有且未满的工具修到满耐久 |
| POST | `/api/commands/build` | `{"buildingId":"kiln"}` | 扣料并追加新实例（如 `kiln#1`），默认选中当前最先解锁的可用配方 |
| POST | `/api/commands/set-recipe` | `{"machineId":"smelter#1","recipeId":"smelt_tin"}` | 换配方；重置实例进度并放弃已扣投入 |
| POST | `/api/commands/set-enabled` | `{"machineId":"kiln#1","enabled":false}` | 暂停/继续；保留当前周期进度与已扣投入 |
| POST | `/api/commands/claim-milestone` | `{"milestoneId":"bronze_age"}` | 领取里程碑；可能改变 `ageId` |
| POST | `/api/commands/ack-offline-report` | 无（或 `{}`） | 清空待确认离线报告，返回最新状态 |

所有指令成功都返回完整的 `StateResponse`，前端 `applyState` 只维护一条更新路径。接口没有客户端版本号/乐观锁；`GameService` 方法同步，多个标签页的指令按到达顺序在最新服务端状态上执行。

### 8.3 错误契约

```json
{ "code": "LOCKED", "message": "行动「开采·铁」需要在「青铜时代」解锁" }
```

| 错误码 | HTTP | 触发 |
|---|---:|---|
| `NOT_FOUND` | 404 | 行动/设备/配方/实例/里程碑/工具不存在，或尚未拥有要修理的工具 |
| `LOCKED` | 409 | 内容在当前时代尚未解锁，或制作站所需建筑未建成 |
| `LIMIT_REACHED` | 409 | 设备数量已达 `maxCount` |
| `INSUFFICIENT_RESOURCES` | 409 | 建造或工具修理的材料不足（消息列出每种缺口） |
| `NOT_READY` | 409 | 里程碑未完成（消息列出未满足条件及当前值） |
| `ALREADY_CLAIMED` | 409 | 里程碑已领取 |
| `INVALID_REQUEST` | 400 | 字段为空、请求体不是有效 JSON 等 |
| `SAVE_FAILED` | 500 | 写盘失败（权限、磁盘空间等） |

规则异常由 `GameCommandException` 携带稳定 `Code` 抛出，再由 `ApiExceptionHandler` 统一映射；前端 `requestJson` 读取 `code/message` 并给出错误提示，同时重新渲染服务端状态。

## 9. 存档、并发与可靠性

### 9.1 存档信封

`SaveGame` 是落盘的最外层信封：

```json
{
  "schemaVersion": 3,
  "contentVersion": "steam-age/1",
  "savedAtEpochMillis": 1797511001796,
  "state": {
    "ageId": "frontier",
    "activeActionId": "gather_wood",
    "actionProgressMillis": 0,
    "resources": {},
    "lifetimeProduced": {},
    "machines": [],
    "claimedMilestones": [],
    "activeCraftingId": null,
    "craftingProgressMillis": 0,
    "toolDurability": {},
    "claimedQuests": []
  }
}
```

- `savedAtEpochMillis` 等于写出时的 `lastSimulatedAtEpochMillis`；它是下次读档计算离线的起点。
- 存档路径可由配置指定；父目录自动创建。默认 `./data/save.json` 已被 `.gitignore` 忽略。
- 使用 Jackson `ObjectMapper` 序列化，便于测试读取和人工排查。

### 9.2 写出策略

1. 若父目录不存在则创建；
2. 将完整 JSON 写入同目录的 `save.json.tmp`；
3. 若原存档存在，先复制一份到 `save.json.bak`；
4. 用 `ATOMIC_MOVE + REPLACE_EXISTING` 替换正式存档；文件系统不支持原子移动时退回普通替换；
5. 指令成功后立即调用保存；推进时间后把 `dirty` 置为真，由定时任务（默认 15 秒）写盘；启动完成与 `@PreDestroy` 优雅关闭时也保存。

`GameService.autosave()` 不推进时间。调度线程与请求线程通过 `synchronized` 方法串行，避免同一时刻一个线程在写档、另一个线程在改状态。

### 9.3 读档与坏档隔离

1. `JsonFileSaveRepository.load()` 读取 `schemaVersion`：1 走 `LegacySaveV1 → SaveMigrations.fromV1`（补 `null / 0 / 空 map`），2 走 `LegacySaveV2 → SaveMigrations.fromV2`（补 `claimedQuests` 空集），3 读当前 `SaveGame`，其他版本抛 `SaveLoadException`；返回前统一迁移到当前版本。
2. `SaveStateValidator.validate(state, catalog)` 交叉检查：未知时代/资源/行动/设备/配方/里程碑/任务/工具/制作配方；库存越界；库存大于累计产出；行动未解锁、进度不小于周期；当前制作配方的时代/制作站建筑/进度；工具耐久范围；设备数量超上限；配方属于别的设备或尚未解锁；未运行却有进度；运行中却没有配方；已领取的推进到后面的时代但当前时代更早；已领取任务 ID 存在且未在更晚时代解锁。
3. JSON 解析失败或校验失败时，`GameService` 记录错误并调用 `quarantineCorruptSave()`，把原文件改名为 `save.corrupt-<epochMillis>.json`，保留 `.bak`，然后才开始新游戏；新档随后另存为正常的 `save.json`。
4. 若隔离文件本身失败，异常向上抛出，应用启动失败而不是覆盖原档。

前端当前没有手动“重置游戏”按钮；需要重新开始时，停止服务后删除或重命名 `data/save.json` 与 `.bak` 即可。

### 9.4 并发模型

- 单 JVM、单玩家会话、单存档槽；`GameService` 的公开方法均为 `synchronized`，`GameEngine` 无状态且线程安全。
- 多个标签页会共享同一状态；轮询可能先后到达，但每个响应都包含服务端权威状态，前端用请求序号避免旧响应覆盖新响应。
- 不支持两个服务进程同时指向同一个存档文件；最后写入者会覆盖另一方。
- 若未来提供公网多人，应把会话锁/事务下沉到数据库，而不是继续依赖进程内锁。

## 10. 界面与体验设计

### 10.1 视觉方向

- **参考梅尔沃放置的部分**：左侧技能式导航、右侧常驻状态/物品库、中央内容区、章节式页面标题、低饱和深色底、黄铜色重点和明显的当前行动状态。
- **不照搬的部分**：不复制其布局像素、图标、文案、技能系统或数值；不使用任何外部图片/字体/CDN，离线启动页面也能完整显示。
- **气质**：深石板蓝绿底 + 黄铜主色 + 低饱和的绿色/蓝色状态色；细网格背景和少量衬线展示字让界面更接近“工业记录簿”而不是普通后台面板。
- 设计令牌位于 [styles.css](../game-server/src/main/resources/static/styles.css) 顶部：`--bg: #0b1218`、`--brass: #e2b455`、`--green: #88c9a5`、`--blue: #83b9d6`、`--red: #f09683`。

### 10.2 PC 桌面布局与窗口适配

本项目**只开发 PC 桌面端**，不提供手机/平板布局或原生 App。页面以 1440×900 为设计基准，并保留一档较窄桌面窗口的折叠布局：

| 桌面视口 | 布局 |
|---|---|
| 常规桌面（> 1180px） | `228px 导航 + 自适应主区 + 332px 右栏`；侧栏和右栏在页面内吸附滚动，顶栏吸顶 |
| 较窄桌面窗口（约 1000–1180px） | 导航留在左侧；右栏移到主区下方，改为两列卡片、材料库横跨整行四列 |
| 小于 1000px | 不属于支持范围；`html` 设定 1000px 最小宽度，浏览器会出现横向滚动，不会切换成手机布局 |

当前样式只保留 `max-width: 1180px` 的桌面窄窗口断点；原有 `900px` 与 `560px` 两档手机/平板断点及“右栏纵向堆叠”等移动端规则已经移除。建议使用 1024×768 及以上桌面视口，本次验收使用 1440×900 与 1024×768。

### 10.3 页面

1. **采集行动**：展示全部行动的图标、说明、单次产出、周期、工具要求与锁定状态；工具未备的行动显示红色要求与“工具未备”说明而不是开始按钮，已有可用工具的要求变绿。当前行动高亮并显示实时进度/等待工具；新游戏展示三步起步指引（采原木/沙砾 → 劈板/削棍/打制燧石 → 建工作台与木/燧石工具 → 熔炉/研钵/焦炉/勘探/铁工具 → 冶炼炉铸出 4 块青铜锭并领取「铸出第一炉青铜」进入青铜时代）。行动网格下方「勘探情报」按 `oreSites` 展示矿点类型（保底露头/小矿/矿脉点）、每周期产量、周期、工具要求和出生区保底标记。
2. **手工制作**：内置目录已有 26 个制作配方（含火把、矿物探测器、锭模/铸件模、6 种铁工具与 6 个工具条件板材/棒材/零件），因此当前导航为五项。按制作站分组展示配方、输入/输出（包含工具产出 chip）/周期和工具要求（如“木斧 或更高”“铁锯 + 铁锉”）；没有可用工具的门槛配方不显示开始按钮，顶部显示当前制作任务、原料/工具等待与实时进度，支持开始、切换确认、停止确认。「随身工具」区展示耐久、损坏、修理成本与修理按钮。
3. **工坊产线**：当前已解锁设备按内容目录顺序显示；尚未解锁的设备收在可展开的“后续时代”折叠区，避免首屏被未来内容淹没。设备卡展示拥有数量、成本进度、建造按钮，以及每台实例的配方选择、状态、流程、进度条和暂停/继续；工作台等制作站建筑标为“制作站”，建成后提示去「手工制作」；带 `blueprintId` 的焦炉与冶炼炉显示“蓝图 3×3”标签（悬停可看蓝图说明）。`legacy=true` 的炭窑/粗炼炉/青铜工坊显示虚线「旧线」标签，工坊页顶部说明条写明它们为旧存档保留、不再计入青铜收束。配方右侧同时显示全部资源输出，焦炉的木炭×3 与杂酚油×1 两个副产物都直接列在设备行上；抽象冶炼炉的配方输入里，石质锭模以虚线 chip 明确标“不消耗”，黏土斧/镐头模则是普通消耗输入。
4. **时代里程碑**：以纵向时间线展示所有时代及解锁内容；只列出当前可见（已解锁/已领取）的里程碑，显示条件进度、推进目标和领取按钮。`bronze_age` 现名「铸出第一炉青铜」，显示“冶炼炉×1”和“累计产出 青铜锭×4”两个条件；满足后按钮为“迈入青铜时代”，领取后显示已领取并推进时代。
5. **任务书**：第五个导航页，分「主线任务 / 可选任务」两区。每张卡显示图标、名称、描述、主线/可选标签、进行中/条件达成/已领取状态、复用条件进度条和一次性奖励 chip；可领取时有「领取奖励」按钮，已领取只显示标记且没有按钮。顶部 `#quest-next-banner` 显示主线下一步。领取成功 toast 显示奖励与下一步；领取时代里程碑导致时代变化时 toast 显示“新解锁任务”，新解锁的青铜可选任务随即出现在任务页。
6. **右栏**：「此刻」显示当前手工行动、实时进度和设备摘要；「下一步 · 主线任务」显示当前未领取主线的名称、条件进度和可领取按钮；「材料库」显示全部资源的图标、名称与库存（悬停提示累计产出）；「下一站/终章目标」显示下一时代或当前终章里程碑的条件进度。
7. **弹窗**：离线报告、玩法说明（含任务书与下一步）、切换手工行动/制作配方/设备配方、停止制作确认。离线弹窗在确认前不会自动消失；玩法/确认弹窗支持 `Esc` 与点击遮罩关闭，离线弹窗必须点确认。

### 10.4 emoji 图标策略

当前没有独立的美术资源表。所有可见图标来自内容定义的 `icon` 字符串（emoji）：导航有 5 个固定图标（制作页仍只在目录含制作配方时显示），时代有 3 个，行动、设备、资源、工具、任务有自己的占位 emoji。替换成 SVG/图标名时只需要改内容定义和渲染函数，不需要改引擎或存档；`ResourceDef.category` 已存在，可用于后续按类别换图或分组。当前不把 emoji 编码进任何存档字段。

### 10.5 前端状态与轮询

- `boot()` 并行获取 `/api/catalog` 与 `/api/state`，渲染外壳、可见导航页面（当前内置目录为五项）和右栏；页面目标由 `location.hash` 决定，切换页面用 `history.replaceState` 记录。
- 每个 `tickMillis` 轮询一次 `/api/state`（页面隐藏时暂停，恢复可见立即刷新）。服务端状态是唯一真相；客户端用 `performance.now()` 在两次响应之间仅做**视觉进度插值**，不据此修改库存或周期。
- 所有命令使用 `fetch(..., {cache: "no-store"})`；成功时用返回的 `StateResponse` 整体重渲染，失败时弹 Toast 并重渲染服务端状态。
- 轮询不会在用户操作表单（例如配方下拉框或按钮获得焦点）时替换主内容，避免打断键盘/下拉操作；切页后 `#main` 获得焦点不会阻塞后续轮询。
- 请求序号避免“先发出的轮询响应晚于指令响应到达”时覆盖新状态。
- 页面 `visibilitychange` 恢复时立即刷新；如果离线时长达到阈值且有收益，`offlineReport` 到达后弹出报告。
- 前端把内容目录中的名称、说明、ID 等文本插入 HTML 前经 `esc()` 转义（图标按受信任内容渲染）；Toast 使用 `textContent`。
- 支持 `prefers-reduced-motion`（关闭动画/平滑滚动）和 `:focus-visible`；有跳转到主内容的 skip link。

## 11. 非功能设计与安全

- **本地优先**：`server.address` 默认 `127.0.0.1`，不提供登录。它定位为个人单机服务，不应直接暴露到公网；若将来要远程访问，至少需要 TLS、认证、CSRF 防护和按用户隔离存档。
- **依赖性**：运行只需 JDK 21 与 Maven；浏览器不需要 Node、npm 或外部 CDN。`mvnw`/`mvnw.cmd` 仅作为 Maven 版本固定入口。
- **可观测性**：Spring 控制台日志记录会话就绪（时代、设备数、离线上限）、坏档隔离、保存失败；日志文案使用英文短句，避免 Windows 旧控制台编码导致的乱码。业务错误以 JSON 返回给界面。
- **资源保护**：服务端把单次请求可结算的真实离开时长封顶为 8 小时；库存与累计产出使用饱和加法；读档拒绝负值、越界和未知 ID。
- **异常处理**：规则错误不改变状态（引擎返回新对象或在修改前校验）；`SavePersistenceException` 映射为 500 `SAVE_FAILED`；隔离坏档失败会阻止启动，避免覆盖原档。
- **性能**：规则引擎纯内存、无 I/O；一次 `/api/state` 的推进量等于距上次请求的时间（封顶 8 小时）。前端每 100ms 只做 DOM 进度条样式更新，每秒一次完整状态拉取。当前规模下不需要引入缓存、消息队列或数据库。

## 12. 测试与验证

### 12.1 自动化测试（随 `mvn test` 运行）

共 **88** 个 JUnit 5 测试：

| 测试类 | 数量 | 覆盖内容 |
|---|---:|---|
| `ContentCatalogTest` | 3 | 内置内容包时代与数量（45 资源/19 行动/12 设备/28 设备配方/11 工具/2 制作站/26 制作配方/2 结构蓝图/6 矿点/11 任务：6 主线+5 可选）；无效引用一次性汇总报错；重复 ID 拒绝 |
| `ContentModelSkeletonTest` | 3 | 工具（含修理成本）/采集工具要求/制作站/制作配方/工具产出/蓝图/矿点/`reusableInputs` 通过目录校验；内置起手链、焦炉蓝图与矿点引用通过断言；矿点不一致与 `reusableInputs` 和 `inputs` 重叠汇总报错 |
| `FutureAgeExtensionTest` | 1 | 不改引擎追加新内容包：新年龄、新设备/配方/资源、里程碑推进和产出 |
| `CraftingEngineTest` | 9 | 制作任务循环与多输出；工具等级/耐久/ID 选择与损坏；缺料/缺工具不扣料；制作站解锁；切换/停止；制作优先于设备；含制作的分块等价；工具产出授予/修满耐久与增益计数；制作状态/工具校验 |
| `ToolDurabilityEngineTest` | 7 | 采集按周期磨损工具/全部损坏后停止；等待后修理恢复且满耐久无操作；修理归属与资源校验；周期中修理不重置进度且不重复扣耐久；切换行动不退款；制作先于采集争用同一把工具；含采集工具的分块等价 |
| `StoneAgeStarterTest` | 3 | 从空新档只靠起始手工/徒手/工作台配方到工作台（13.6 秒）与木斧（18.4 秒）；3:1 燧石链与燧石斧；缺斧时配方/行动等待、有斧后解锁更快配方/行动 |
| `FireAndSoilTest` | 3 | 熔炉缺木材不扣矿也不启动，补木材后木火炼铜/锡；研钵 6 沙砾→3 燧石 vs 徒手→2；从空新档只靠采集、工作台与熔炉烧出砖 2 与焦炉砖 1 |
| `CokeOvenTest` | 3 | 差一根原木整轮停机、补足后同时产出木炭 3 + 杂酚油 1；两台焦炉并行、煤→焦煤不产杂酚油；火把配方消耗杂酚油/木棍/纤维并可循环 |
| `ProspectingTest` | 4 | 空新档无工具拾取铜/锡，6 处矿点与对应行动完全一致；缺探测器等待、有探测器后 3.5/4 秒得 2 矿石且单位时间更快；矿脉需探测器+木镐且各耗 1 耐久；矿物探测器在工作台制作及用铜锭+燧石修理 |
| `SmelteryRulesTest` | 4 | 1 矿石→1 熔融金属、3 熔融铜+1 熔融锡→4 熔融青铜→4 青铜锭；黏土锭模一次消耗、石质锭模重复浇铸；缺熔岩/缺石模/金属不足整轮停机且不扣输入；熔岩与两种锭模可从正常内容制得 |
| `SmelteryBlueprintTest` | 2 | 3×3 冶炼炉蓝图的行布局（炉体/控制器/熔岩容器/排液口/浇注台、中心空气）、控制器坐标、旋转/共墙标志与建筑引用；黏土斧/镐头模工作台制作后各耗 2 熔融青铜与一次性模，铸成青铜斧头/镐头 |
| `IronToolGroupTest` | 3 | 六种铁工具可在青铜时代工作台制作（tier3/128 耐久/每族至少被一个配方要求）；六种板材/棒材/零件的输入、输出、时代与工具条件；缺两件、缺一件与铁锯损坏时等待且不扣铁板/工具耐久，补全后各扣 1 耐久产出铁齿轮 |
| `QuestBookTest` | 4 | 内置 11 个任务（6 主线+5 可选）及奖励/下一步；至少两条可并行推进，领取后下一步推进且重复领取报 ALREADY_CLAIMED；可选任务未达成/锁定不发放，领取奖励同时进入库存与累计；纯数据追加任务可用且坏任务数据被目录校验拒绝 |
| `BronzeClosureTest` | 3 | `bronze_age` 新要求为冶炼炉×1 + 累计青铜锭×4；旧线工坊不再完成任务；新冶炼炉路线铸出 4 青铜锭并 claim 到 bronze；三种旧线建筑 legacy=true 且旧配方仍在 |
| `GameEngineTest` | 10 | 新档初始态；采集挂机与切换；设备扣料/待机；暂停保留与恢复；换配方重置；成本/上限/解锁校验；600 秒一次推进 vs 600 次分块完全一致；青铜与蒸汽里程碑；库存饱和 |
| `GameApiTest` | 1 | Spring 上下文启动；目录包含条件类型、11 个 quests 与其它列表；schema 4、state.claimedQuests 与 claim-quest 新命令（含未达成/未知任务）；材料不足、锁定、缺字段、未知对象与未知工具的 HTTP 状态码与错误码；首页 HTML 可达 |
| `GameServiceTest` | 8 | 选择行动持久化与重载；10 分钟 / 10 小时离线报告与 8 小时封顶；20 小时停机后的重启结算；自动存档不推进时间；空转新档不弹空离线报告；启动时迁移 v1 存档；离线制作工具进入报告与工具状态；坏档 JSON 隔离 |
| `SaveMigrationTest` | 7 | v1/v2→v4 迁移并补默认世界；v3→v4 保留 claimedQuests 并加默认确定性世界；v4 带工具/任务/自定义世界 roundtrip；v1 旧线存档迁移后校验；不支持的 schema 版本被拒绝 |
| `StoneAgeBalanceTest` | 3 | 积极策略：实际×5.5 的时长缩放、63.70 分钟落在 45–70、事件预算/±25%、最长推进 44s、最少开放目标2、同输入重跑完全可复现；放置策略阶段间各离开10分钟×7，125.60分钟≤8h；偏科无任何工具/焦炉/探测器仍23.13分钟到 bronze，无死局 |
| `BalanceDesignConstraintsTest` | 1 | 铜/锡矿点供给 vs 冶炼炉熔化、原木供给 vs 2台焦炉、木炭供给 vs 2台粗炼炉均 ≥1.2×；3熔融铜+1熔融锡=4熔融青铜=4青铜锭单位守恒；积极玩家手工占用在50–80%留出切换余量 |
| `WorldGeneratorTest` | 4 | 世界几何/默认种子/出生点；100 seeds 出生区块保底水/沙/黏土/沙砾/石/树/铜/锡/熔岩且可从出生点步行靠近；同种子快照相等/异种子不同/越界拒绝；跨区块高度/湿度边界连续 |
| `WorldStateValidatorTest` | 2 | withPlayer 访问新区块、withOverride 覆盖生成器瓦片；玩家越界/区块越界或坏键/未知瓦片/坏覆盖键/负worldTicks被校验汇总拒绝 |

测试全部通过，构建命令：`mvn test`（`mvn clean package` 会同时重新运行它们并产出可执行 jar）。

### 12.2 本次交付额外做的浏览器验收（不在 Maven 内）

用本机桌面 Chrome（无头模式）对真实服务做了 PC 端交互检查：

- 1440×900：初始行动页、选中伐木后库存/进度更新、工坊折叠区、玩法说明、时代页、配方切换确认弹窗、取消后表单回到原配方且服务端未改变、暂停/继续水井、领取终章里程碑、离线报告（9 小时 → 8 小时 + 1 小时跳过提示）、确认后弹窗关闭。
- 1024×768：确认视觉切换到“左侧导航 + 主区 + 下方两列右栏”的较窄桌面布局；行动页、工坊页与时代页均可正常操作且无横向溢出。
- S1.2：内置目录下导航仍为三项，直接访问 `#crafting` 回退到采集页；用仅存在于临时浏览器路由中的含制作配方目录验证“手工制作”页的工具要求/已有工具高亮、开始、切换确认、停止确认、进度更新与数字键切页；真实内置内容与存档不受 fixture 影响。
- S1.3：在含工具/采集要求的临时路由目录中验证：无可用斧时活跃行动显示“等待工具”并不动进度；制作页「随身工具」显示损坏、耐久 0/2 与“原木×1”修理成本；点击修理后资源从 2 变 1、耐久 2/2、工具状态恢复、采集工具要求由红转绿；内置目录导航与内容仍保持三项/无工具区。
- S1.4：真实新档（内置目录）验证导航四项、引导文字、10 张行动卡、8 张制作卡、三张徒手配方可开始、工作台制作站仍锁定并提示“需先建成「工作台」”、工坊页工作台带“制作站”标识且材料不足禁用；用真实目录 + fixture 验证造好工作台且没有斧时「斧劈木板」显示“工具未备”且无开始按钮，获得木斧后按钮出现、工具要求转绿、工具带显示 30/30、行动卡可开始。1440×900 与 1024×768 均无横向溢出。
- S1.5：真实内置新档验证 12 张行动卡（含取沙/挖取黏土）、25 项材料库、熔炉/研钵建筑卡（成本分别为石块 8+黏土 3、石块 2+燧石 1）与更新后的引导/帮助；fixture 中已有熔炉与研钵，验证熔炉的 4 个配方选项、研钵配方行、进度展示与无横向溢出。
- S1.6：真实内置新档验证 14 张行动卡（采煤缺镐显示工具未备、采集纤维可开始）、30 项材料库（煤/焦煤/杂酚油/植物纤维/火把）、11 张建筑卡、焦炉建筑“蓝图 3×3”标签与帮助文案；fixture 中两台焦炉分别运行干馏原木与炼焦煤，验证配方下拉两项、木炭/杂酚油/焦煤副产物同时可见、两条进度条和运行状态；1440 与 1024 视口无横向溢出。
- S1.7：真实内置新档验证 18 张行动卡、6 张「勘探情报」矿点卡（铜/锡三类，露头带“出生区保底”标签）、探测/矿脉行动缺工具提示；fixture 中补上矿物探测器与木镐后验证对应行动开始按钮出现、工具要求转绿、工具带显示探测器 48/48 与耐久；1440 与 1024 无横向溢出。
- S1.8a：真实内置新档验证 19 张行动卡（含舀取熔岩）、36 项材料库（熔岩、三种熔融金属、两种锭模）、12 张建筑卡与抽象冶炼炉卡、帮助里的熔铸说明；fixture 中冶炼炉运行石质锭模浇铸，验证 5 个配方选项、熔融青铜输入、石质锭模虚线“不消耗”chip、进度条和 1440/1024 无横向溢出。
- S1.8b：真实内置新档验证 40 项材料库（含黏土斧/镐头模与青铜斧/镐头铸件）、14 张制作卡（含捏制两种黏土部件模）、冶炼炉建筑“蓝图 3×3”标签；fixture 中运行浇铸青铜斧头的冶炼炉，验证 7 个配方选项（含浇铸青铜斧头/镐头）、熔融青铜×2 与黏土斧头模输入、进度条，1440 与 1024 无横向溢出。
- S1.9：真实内置新档验证 45 项材料库（含铁棒/铁齿轮/铁螺丝/铁丝/铁框架）、26 张制作卡（含 6 个铁工具制作配方与 6 个工具条件零件配方）、帮助文案；fixture 为青铜时代 + 已建工作台 + 铁锯/铁锉 128 耐久，验证「锤锻铁板」缺铁锤时显示工具未备且无开始按钮，「锯制铁齿轮」有开始按钮并显示两枚绿色工具条件，「制作铁锤」可开始，工具带显示铁锯 128/128；1440 与 1024 无横向溢出。
- S1.10：真实内置新档验证第三步“走向青铜收束”引导、帮助中的 4 块青铜锭/旧线说明、工坊页 3 个虚线「旧线」标签（炭窑/粗炼炉/青铜工坊）和说明条、冶炼炉不带旧线标签、时代页里程碑更名为「铸出第一炉青铜」且只列“冶炼炉×1 + 累计青铜锭×4”；fixture（frontier、冶炼炉×1、累计青铜锭×4）显示“条件达成”与领取按钮，点击后取消领取按钮、显示已领取并进入 bronze；1440/1024 无横向溢出。
- S1.11：真实内置新档验证 5 个导航项（含任务书）、右侧“下一步 · 主线任务”卡显示「先动起手来」及原木 0/3 条件、任务书 10 张可见任务卡（6 主线+4 可选、均进行中）、第一张卡的条件/奖励 chip、顶部下一步横幅、帮助含「任务书与下一步」。fixture（原木3）中在任务卡领取 `q_first_wood`：卡片变已领取、奖励木板×2同时进入库存与累计、toast 显示奖励与“下一步：搭起工作台”、顶部横幅与右侧卡同步推进、其余 9 个任务仍进行中；fixture（frontier、冶炼炉×1、累计青铜锭4）领取青铜里程碑后 toast 显示“进入「青铜时代」！新解锁任务：「可选：锯一只铁齿轮」”，任务页变 11 张卡、可选 5 个；全部 1440/1024 无横向溢出、控制台无错误。
- S1.12：默认 Spring 配置下 `/api/catalog` 的 `gather_wood.durationMillis=16500`；真实新档浏览器验证伐木行动卡显示“16.5 秒”、19 张行动卡、任务书 10 张卡、右栏仍指向「先动起手来」，1440/1024 无横向溢出、控制台错误 0。平衡时间线由 Maven 内的模拟器测试给出，不依赖浏览器计时。
- S1.13：发布封板检查以真实新档重新生成 `docs/images/overview.png`（行动页）、`quest-book.png`（任务书）、`workshop.png`（工坊）；验证侧栏 `v0.2.0 · 石器纵切`、5 个导航、19/10/12 张卡、3 个旧线标签、冶炼炉“蓝图 3×3”、第一里程碑「铸出第一炉青铜」、帮助与 16.5 秒周期；1024 无横向溢出、控制台错误 0。最终构建与 80 测试通过，发布/迁移/回滚另见 [S1.13 发布说明](release/s1-13.md) 与 [CHANGELOG](../CHANGELOG.md)。
- 手机/平板视口（例如 390×844）不在支持范围，不作为验收项。
- 检查期间浏览器控制台无错误（`0` 个 `pageerror` / `console.error`）。

这些检查脚本使用临时目录内的 Playwright，未加入仓库构建依赖，因此不会影响“Java 为主”的交付和启动要求。

## 13. 已知边界、风险与后续路线

### 13.1 已知边界

1. **只有共享库存**。设备没有独立输入/输出仓，也不能指定“先把原料给哪台”；争用按实例顺序贪心。这简化了物流，却限制了真实工厂的分流策略，下一阶段最值得升级。
2. **蒸汽只是普通物品**。没有压力、管网、温度或流体守恒的空间维度；锅炉和锻锤通过同一库存竞争。这足以验证蒸汽时代的资源链，但不等同于 GTNH 的完整蒸汽机械体系。
3. **手工行动无技能/随机性，世界仍只有 core 模型、尚未接 REST/Canvas 与多方块摆放**。行动仍是固定周期固定产出；起手资源到青铜收束的完整荒野流程（工具、熔炉/研钵、焦炉、勘探、冶炼炉与 3×3 蓝图元数据、铁制工具与条件零件、青铜收束里程碑、任务书与下一步提示）已可玩；第 11 轮按默认 A 与低风险旧线变体执行（三章保留；旧 `kiln/smelter/workshop` 保留并标旧线，不隐藏，旧线青铜工坊仍产出后期青铜零件），若改选 D1=B/隐藏旧线需另做迁移。W1.2/W1.3 已有 `WorldState`/`WorldGenerator` 和 schema v4 持久化（确定性有限160×160世界/出生保底/区块访问/瓦片覆盖），但**尚无 `GET /api/world`、移动/采集 API、Canvas 页面、真实多方块、世界容器与怪物**（W1.4 起）；焦炉/冶炼炉的 3×3 蓝图只做形状/引用校验与 UI 展示，不要求真实摆放（W1.8/W1.13）。S1.12 已用真实引擎策略模拟确认无死局与首轮首通时间。共享库存无容量上限，满载停机仍待 W1.9/W1.13a；若要做“梅尔沃式技能等级”，需要新增状态与存档迁移。
4. **单存档且无导入导出**。玩家想保留多个世界只能手工复制文件。写盘失败时的错误提示清楚，但没有自动重试队列。
5. **存档迁移覆盖 v1→v2→v3→v4**。v4 的 `SaveGame.world` 为兄弟字段，v1/v2/v3 迁移都补默认世界；未知版本仍隔离；后续每次 schema 升级都必须新增显式迁移、链式升级与回归测试，不能只改版本号。
6. **数值已完成首轮统一调参，不是长期平衡的终点**。S1.12 用统一 ×5.5 时长系数把积极首通从 11.58 调到 63.70 分钟，并记录三种策略、机器链供需比与手工瓶颈；成本/产出仍沿用原型，后续若逐项调整需要重跑 [S1.12 平衡报告](balance/stone-age-s1.12.md) 的模拟器与约束断言。
7. **单机本地假设**。无鉴权、无公网加固；只适合 `127.0.0.1` 的个人使用。
8. **emoji 依赖系统字体**。不同操作系统的 emoji 外观有差异；正式美术阶段应替换为 SVG 或图标字体。
9. **只支持 PC 桌面浏览器**。不维护手机/平板布局，不保证小于 1000px 的窗口体验；如需移动端，应另立触控交互与布局设计。

### 13.2 推荐的下一步

| 优先级 | 工作 | 说明 |
|---|---|---|
| P0 | 数值与节奏遍历 | 用脚本/表格跑长期挂机模拟，检查首次进入青铜、蒸汽的时长和设备瓶颈；保留内容包可替换性 |
| P0 | 存档迁移接口 | 明确 schema 演进步骤，避免下一次改状态模型时只能隔离旧档 |
| P1 | 独立仓/管网/蒸汽网络 | 将共享库存升级为有容量与连接关系的模型，这是最接近 GTNH 体验的增量 |
| P1 | 研究/任务系统 | 用里程碑之外的解锁条件消耗中间品，让“套娃”产生更多中短期目标 |
| P1 | 导入导出、多个存档槽、SQLite 仓储 | 面向长期可玩性与数据安全 |
| P2 | SVG 美术与音效、设置页 | 将 `icon` 从 emoji 迁移到 SVG 标识符；提供声音/动画开关 |
| P2 | 桌面安装体验（PWA）、国际化 | 当前中文界面与 PC 桌面布局已可用；桌面 PWA/多语言在内容稳定后再做 |

### 13.3 关键决策记录

| 编号 | 决策 | 原因 |
|---|---|---|
| D1 | 模块化单体（core + server） | 单玩家、纯内存模拟；减少部署与一致性的复杂度，同时保证规则可独立测试 |
| D2 | 请求驱动推进，定时器只负责写盘 | 让浏览器关闭与服务停机使用同一离线规则，避免自动存档绕过 8 小时上限 |
| D3 | 内容类型用带 ID 的 Java record + 启动校验 | 类型清晰、无需运行时 schema 库；内容错误在启动时汇总暴露 |
| D4 | 事件驱动式按周期完成推进 | 不按真实毫秒逐帧跑；离线几小时可在一次请求内结算，分块结果确定 |
| D5 | 里程碑手动领取 | 晋级是玩家可感知的仪式与明确节点，同时便于 UI 告知解锁内容 |
| D6 | 第一版共享库存、蒸汽当普通物品 | 先验证“多层套娃”的流程与界面，不在第一版就实现物流/流体系统 |
| D7 | JSON 文件 + `.bak` + 坏档隔离 | 运行零基础设施依赖；数据损坏时有恢复余地；仓库接口可替换为数据库 |
| D8 | 原生 HTML/CSS/JS 薄客户端 | 以 Java 为主，避免在框架与前端工具链上分散第一阶段精力；所有内容由目录渲染 |

## 14. 代码索引

- 规则引擎：[GameEngine.java](../game-core/src/main/java/com/gearbound/core/engine/GameEngine.java)
- 状态模型：[GameState.java](../game-core/src/main/java/com/gearbound/core/model/GameState.java)、[MachineState.java](../game-core/src/main/java/com/gearbound/core/model/MachineState.java)
- 内容目录与校验：[ContentCatalog.java](../game-core/src/main/java/com/gearbound/core/content/ContentCatalog.java)
- 内置内容：[SteamAgeContentPack.java](../game-core/src/main/java/com/gearbound/core/content/SteamAgeContentPack.java)
- 读档语义校验：[SaveStateValidator.java](../game-core/src/main/java/com/gearbound/core/save/SaveStateValidator.java)
- 会话时钟与离线结算：[GameService.java](../game-server/src/main/java/com/gearbound/server/game/GameService.java)
- 文件存档：[JsonFileSaveRepository.java](../game-server/src/main/java/com/gearbound/server/persistence/JsonFileSaveRepository.java)
- 接口入口：[GameController.java](../game-server/src/main/java/com/gearbound/server/api/GameController.java)
- 前端入口：[index.html](../game-server/src/main/resources/static/index.html)、[app.js](../game-server/src/main/resources/static/app.js)、[styles.css](../game-server/src/main/resources/static/styles.css)
- 扩展示例测试：[FutureAgeExtensionTest.java](../game-core/src/test/java/com/gearbound/core/content/FutureAgeExtensionTest.java)

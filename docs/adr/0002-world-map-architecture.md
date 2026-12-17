# ADR 0002：2D 世界纵切的架构与数据边界

| 项目 | 内容 |
|---|---|
| 状态 | 已采纳（W1.1，2026-12-17）；W1.2 世界模型/生成器与 W1.3 schema v4/迁移已按本 ADR 落地 |
| 前置 | S1.13 已发布 v0.2.0；D2 俯视网格、D4 低惩罚默认；D5 S1.12 后再开 W 轨 |
| 影响 | `SaveGame` schema v4；新增 `WorldState`、`WorldGenerator`、`WorldService` 与世界页面；不改变卡片产线规则 |

## 1. 背景

现有 v0.2.0 是确定性的卡片放置纵切：`GameEngine` 只处理抽象行动/制作/设备，`GameState` 不含坐标或区块。接下来的最小可用世界纵切需要：看得见的 2D 地图、可移动与探索的区块、真实多方块、地图上的存储容器和夜间怪物。

首版地图是**独立页面入口**与独立状态对象，不把坐标塞进 `GameEngine`、也不重写现有卡片界面。卡片产线继续可用；地图只通过明确的桥接命令影响材料库和机器实例。

## 2. 视角、单位与区块

- **视角**：俯视正交 2D 网格（D2 默认）。`x` 向右、`y` 向下，每格一个 tile；不引入等距透视。
- **逻辑 / 像素**：一个 tile 的逻辑大小是 **32×32 逻辑像素**；Canvas 的 CSS 尺寸可由容器决定，内部 backing store 乘 `min(devicePixelRatio, 2)`。镜头跟随玩家并可在已探索区域平移；世界坐标不随缩放改变。
- **区块**：**32×32 tiles**。世界是有限地图 **5×5 区块 = 160×160 tiles**，坐标为 `0..159`；首版不做无限流式世界。
- **出生点**：固定落在中央区块 `(2,2)` 内的 `(80,80)`（瓦片坐标）。出生区块必定有草/树、水（不可走但可见）、沙、黏土、沙砾、石、铜露头、锡露头；熔岩在出生区块内保证一处。出生点是确定性的，不依赖随机探索。
- **帧率目标**：Canvas 输入响应目标 <100ms；静态重绘只在地图状态/玩家变化时进行，按键移动期间最多每帧重绘（≤60Hz）；不要求实时服务端 tick 循环。
- **首版不做**：无限世界、流式区块淘汰、等高线/斜向移动、客户端物理或客户端权威位置。

## 3. 种子与确定性生成

- `WorldState.seed` 是固定的 `long`。服务器默认 `gearbound.world-seed=20261217`（可配置）；测试可显式传任意 100 个种子。
- 一个区块的地形是**纯函数** `WorldGenerator.generate(seed, chunkX, chunkY)`；不能在生成时消费共享 RNG。给定 seed+坐标，任意时间/线程重算结果一致，不同区块边界处用同一世界坐标/连续噪声，保证相邻区块不突变。
- 地形类型先固定在少量 tile：草、水、沙、沙砾、黏土、石、树、铜露头、锡露头、熔岩。出生区块覆盖固定保底点；其余区块按种子噪声生成（水/沙/草/石/树等），不要求先探索才生成。
- `WorldState` 只存**访问/修改增量**：`visitedChunks`（访问过的区块键，例如 `"2:2"`）、`tileOverrides`（瓦片变更，如采集后的空地、玩家放置的方块）。未访问区块可由种子推导，但服务端只在快照里返回访问过的区块；未访问区域在客户端画成雾。
- 玩家每次合法移动进入新 chunk 时把它加入 `visitedChunks`。首次进入出生区块即视为已访问。`chunk` 键是 `"cx:cy"`；tile 键是 `"x,y"`。
- 生成器只依赖 `game-core`，不依赖 Spring、HTTP 或系统时间。

## 4. 状态归属与 schema v4

**决定**：`WorldState` 是 `SaveGame` 的顶层兄弟字段，而不是 `GameState` 的字段：

```java
public record SaveGame(int schemaVersion, String contentVersion, long savedAtEpochMillis,
                       GameState state, WorldState world) { ... }
```

- `GameState` / `GameEngine` / `SaveStateValidator` 的卡片规则和现有 v3 字段不因坐标/区块而膨胀；不在地图轨里重算卡片的产出速度。
- `WorldState` 初版（JSON 可缺省字段用空集合/null→默认）：
  - `long seed`
  - `int playerX, playerY`
  - `Set<String> visitedChunks`
  - `Map<String,String> tileOverrides`（瓦片修改；含采集后覆盖、放置的简单块/结构块）
  - 后续任务在同一 schema v4 的世界对象里追加：`containers`（坐标→有槽位容器）、`monsters`（实体）、`worldTicks`/`day`（在线世界时间）。
- 读档版本：当前写 **schema v4**；v1/v2 继续走 `LegacySaveV1/2`，v3 新增 `LegacySaveV3`，最后都补一个确定性默认世界（默认 seed 的出生点/已访问区块）。旧档不会因缺少世界字段被拒；新档写出 v4。
- `SaveStateValidator` 仍校验卡片状态；新增世界校验：格子在界内、玩家不可在水/石/树/资源节点上、visited 键格式合法、override 只引用已知 tile/在界内、seed 有限；损坏世界字段拒绝并走既有坏档隔离。
- 世界状态是**服务器权威**与单一真相；`WorldState` 用不可变副本迁移，世界命令要么完全成功返回新状态，要么不改任何字段。

## 5. 服务器权威输入、接口草图与并发

- **首版传输**：REST 意图 + 同步响应（非 WebSocket）。世界页面只在世界页可见时每秒拉 `GET /api/world`，移动/交互后立即用响应刷新；不建立第二个常驻循环。
- 客户端只发送意图；服务端检查边界/可走性/冷却/工具/库存后修改 `WorldState` 并原子保存。任何非法意图返回稳定 `code`（如 `BLOCKED`/`OUT_OF_BOUNDS`/`INVENTORY_FULL`），**不改变状态**。
- 接口草图（W1.4 实现最小集，后续 W1.6–W1.10 补动作）：

```text
GET  /api/world
  -> { seed, width, height, chunkSize, player:{x,y}, visitedChunks:["2:2"],
       chunks: { "2:2": { cx, cy, tiles:[... 32*32 tile id ...] } }, worldTicks }

POST /api/world/move    { dx, dy }             // dx/dy ∈ {-1,0,1}，仅四方向；移动一格
POST /api/world/gather  { x, y }               // 相邻资源节点；同一动作内容/工具规则
POST /api/world/place   { x, y, itemId }       // W1.7：放置简单块或结构的一部分
POST /api/world/break   { x, y }               // W1.7：拆除/回收
POST /api/world/interact{ x, y }               // W1.9：容器/控制器交互
```

移动响应失败用 `409`；成功返回同一份 `WorldView`（前端随后刷新 `/api/state` 让材料库一致）。`WorldView` 只包含 `visitedChunks` 的 tiles，未访问区块不泄露地形。服务端始终按 `WorldState` 当前玩家位置生成视图，不接受客户端上传的任意区块数据。
- 所有世界命令与现有 `GameService` 的公开命令共用同一个 `synchronized` 会话锁；每个成功命令后沿用原有“写临时文件→备份→原子替换”保存（W1.3/W1.4 把 `world` 一并写入）。没有后台写世界线程，不引入新的锁或队列。
- 卡片 `GameEngine` 仍由 `GameService.tickLocked` 按真实时间推进（8 小时离线上限）；**世界不因离线而推进**：`worldTicks` 只在世界页在线命令/可见轮询时按会话时钟推进，离线期间怪物、昼夜不结算（D4 低惩罚；W1.10–W1.11 固定）。载入时世界位置/区块/瓦片覆盖与离线前一致。
- 回滚：世界命令校验在任何写入前完成；序列化失败走既有 `SAVE_FAILED` 且内存状态以最后一次成功快照为准。存档回滚说明见 `docs/release/s1-13.md`；v4 档不能交给 v0.2.0 旧程序直接读。

## 6. 与 `GameEngine` 的边界（后续 W1.6/W1.13）

- 地图采集不复制一套产出表：资源 tile 映射到现有 `GatherActionDef`（例如树→`gather_wood` 的地图版本，或后续共享规则助手），工具条件/耐久/库存都回到 `GameEngine`/统一状态校验；地图不能凭空造出内容目录里不存在的资源。
- 多方块（W1.7–W1.8）：地图存放置/覆盖与控制器坐标，`StructureBlueprintDef` 只提供形状与端口规则；真实摆放校验在 core 的 `MultiblockValidator`。地图上的焦炉/冶炼炉控制器（W1.13）必须绑定同一个 `MachineState` 的生产进度与输入/输出，不允许卡片与地图各算一次。首版桥接只先做焦炉，冶炼炉后接。
- 存储（W1.9）：`WorldState.containers` 是处所绑定的有槽位库存，与全局共享材料库（`GameState.resources`）分开；存入/取出是明确的搬运命令，不偷换成无限全局库存。
- 怪物（W1.11）：`WorldState.monsters` 是确定性世界实体，受昼夜/光照/上限/区块生命周期控制；离线清理，不产生离线袭击。战斗/掉落以 D4 低惩罚为默认（W1.12）。

## 7. 首版明确不做 / 验收

不做：无限世界、服务端实时 tick 线程、WebSocket、多人、客户端权威、流体管网、复杂寻路/群体 AI、完整农场/经济、把地图探索塞进卡片引擎的自动产出。

W1.1 验收：模式、单位、种子、离线冻结、v4 归属与接口草图已钉住；W1.2 可直接写 core 生成器；W1.3 可直接加 `SaveGame.world`/`LegacySaveV3`；W1.4 可直接实现 `GET /api/world` 与 `POST /api/world/move`。后续 ADR 变更需在此文件追加决策记录并链接相应 W 子任务。

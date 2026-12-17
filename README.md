# 齿轮长阶 · Gearbound Idle

一款以 **Java 21** 为主要开发语言的单机放置工业游戏原型。界面借鉴梅尔沃放置的沉稳面板、技能式导航和低干扰挂机体验；流程借鉴 GTNH 的“多层中间品、套娃式加工、长线推进”，当前内容包的目标是走到 **蒸汽时代**，并为后续时代预留内容扩展接口。

![蒸汽时代界面预览（测试存档）](docs/images/overview.png)

> 上图来自测试存档：手工行动正在挂机，材料库里是经过多条产线加工后的物资。

## 当前已经实现

这不是只有目录和空接口的脚手架，而是一条可以从零开始玩的完整纵切：

- **时代**：荒野手作 → 青铜时代 → 蒸汽时代，各时代有明确里程碑与可领取的推进条件。
- **放置循环**：选中的手工行动与已启用设备都会持续自动循环，不需要逐次收菜。
- **复杂产线**：30 种资源、14 项采集行动、11 类设备（共可建 18 台）、21 个设备配方与 9 个制作配方、4 种工具、1 张结构蓝图，覆盖从沙砾、原木到蒸汽核心的加工链。
- **离线结算**：服务端权威时钟；离开后按 100% 效率继续结算，最多计入 8 小时；回归时展示入库物资及超出上限的时长。
- **可靠存档**：JSON 文件、临时文件原子替换、上一版本 `.bak` 备份、读取时语义校验、坏档隔离保留。
- **可扩展内核**：`ContentPack` 叠加内容；`FutureAgeExtensionTest` 已在不修改引擎的前提下追加“电力时代”验证通过。
- **石器起手链已可玩**：内置内容包首批加入沙砾、燧石、木板、木棍、工作台、4 种木/燧石工具与 8 个制作配方；徒手劈板/削棍/打制燧石，工作台制作工具，斧/镐解锁更快的采集行动和更高效的劈板配方；工具会磨损、可修理，schema v2 与 v1→v2 迁移保持兼容。
- **炉火与研钵**：新增沙、黏土、砖与焦炉砖；熔炉用黏土 + 石块建成，以原木作燃料熔炼铜/锡、烧砖与焦炉砖（缺燃料自动停炉）；研钵用石块 + 燧石凿成，把沙砾 → 燧石从徒手 3:1 提升到 2:1。
- **焦炉联产与火把**：焦炉以 8 焦炉砖 + 8 石块建成，可建 2 台并引用 3×3 空心蓝图元数据；4 原木 → 3 木炭 + 1 杂酚油，2 煤 → 1 焦煤；杂酚油 1 + 木棍 1 + 植物纤维 1 可在工作台扎成火把 2。设备卡直接显示全部副产物。
- **PC Web 界面**：原生 HTML/CSS/ES Module，无前端构建步骤；仅面向 PC 桌面浏览器，不提供手机/平板布局。1440×900 与 1024×768 桌面视口均已实际检查，无横向溢出。
- **自动化测试**：54 个 JUnit 测试，覆盖内容校验、起手链与工具产出/耐久、炉火/研钵/烧砖链、焦炉联产/蓝图/火把、离线结算、存档迁移/恢复、坏档处理与 HTTP 接口契约。

## 快速启动

需要 **JDK 21**、**Maven 3.9+**（或直接使用仓库内的 Maven Wrapper），以及 PC 桌面浏览器（Chrome / Edge / Firefox 等）。

```powershell
# 在仓库根目录 F:\GTNH_PE
mvn clean package
java -jar .\game-server\target\gearbound.jar
```

打开 <http://127.0.0.1:8080>。服务默认只绑定 `127.0.0.1`，不需要数据库、账号或外部服务。

使用 Maven Wrapper 时，把 `mvn` 换成 `.\mvnw.cmd`（首次会下载 Maven 3.9.12）。只构建不测试可用 `mvn -q -DskipTests package`。运行测试用：

```powershell
mvn test
```

停止服务在控制台按 `Ctrl+C`；正常关闭时会先结算并保存当前状态。即使进程被强制结束，最近一次成功写入的存档仍可用于离线结算。

### 可选配置

配置位于 [application.yml](game-server/src/main/resources/application.yml)，也可用命令行覆盖：

| 配置项 | 默认值 | 说明 |
|---|---:|---|
| `server.port` / 环境变量 `GEARBOUND_PORT` | `8080` | 本地 HTTP 端口 |
| `gearbound.save-path` / 环境变量 `GEARBOUND_SAVE_PATH` | `./data/save.json` | 存档路径；父目录自动创建 |
| `gearbound.tick-millis` | `1000` | 前端同步状态的间隔 |
| `gearbound.offline-cap-seconds` | `28800` | 离线结算上限，即 8 小时 |
| `gearbound.offline-report-threshold-seconds` | `30` | 达到该时长且确有入库收益时展示离线报告 |
| `gearbound.autosave-millis` | `15000` | 有状态变化时写盘的最小间隔 |

```powershell
java -jar .\game-server\target\gearbound.jar --server.port=18080 --gearbound.save-path=D:/Gearbound/save.json
```

## 怎么玩到蒸汽时代

1. **燧石起手**：先选「伐木」「挖取沙砾」。在 **手工制作** 页劈制木板、削制木棍，三捧沙砾打制一块燧石；到 **工坊产线** 用 4 木板 + 4 木棍建起 **工作台**。
2. **木制与燧石工具**：工作台解锁木斧/木镐（2 木板 + 2 木棍）和燧石斧/燧石镐（再各加 2 燧石）。工具解锁「斧伐林木」「镐采石料」等更快的采集行动，以及更高效的「斧劈木板」配方；工具会消耗耐久，在「手工制作」的「随身工具」中按成本修理。
3. **炉火、研钵与土层材料**：采集「取沙」「挖取黏土」；在工坊用石块 + 黏土建 **熔炉**（可建 2 台），用石块 + 燧石做 **研钵**。熔炉每个周期消耗 1 根原木作燃料：2 铜矿石 → 1 铜锭、2 锡矿石 → 1 锡锭、2 黏土 + 1 沙 → 2 砖、2 黏土 + 1 沙 + 1 沙砾 → 1 焦炉砖。研钵可把 2 沙砾研成 1 燧石（徒手打制仍是 3:1 的对照）。
4. **焦炉、联产与火把**：用 8 焦炉砖 + 8 石块建 **焦炉**（可建 2 台）。「干馏原木」把 4 原木变成 3 木炭 + 1 杂酚油（6 秒）；「炼焦煤」把 2 煤变成 1 焦煤（6 秒）。「采煤」需要任意可用镐，煤块来自浅层煤脉；「采集纤维」后，在工作台用 杂酚油 1 + 木棍 1 + 纤维 1 扎成 2 根火把（0.8 秒）。焦炉目前以抽象设备与 3×3 空心蓝图元数据运行，真实多方块摆放尚未开放。
5. **炭窑与粗炼炉**：若需要更快的木炭或旧熔炼线，再建 **炭窑** 烧制木炭、建 **粗炼炉** 用木炭冶炼金属；同时拾取铜矿石和锡矿石。
6. 在粗炼炉里选择「熔合青铜」（3 铜锭 + 1 锡锭 + 1 木炭 → 4 青铜锭）；攒够 8 块青铜锭并建起 **青铜工坊**。
7. 打开 **时代里程碑**，领取「翻开青铜篇」，进入青铜时代，解锁深层铁矿、铁冶炼与铁板配方。
8. 用青铜工坊生产青铜板、齿轮和管道。建造 **手压水井**、**蒸汽锅炉**，用木炭和水烧出蒸汽；再建 **蒸汽锻锤** 加速零件生产。
9. 组装 **蒸汽机**（4 铁板 + 2 青铜齿轮 + 3 青铜管 + 4 蒸汽）。回到里程碑领取「点燃蒸汽篇」，进入蒸汽时代。
10. 蒸汽时代解锁「组装蒸汽核心」配方。在蒸汽锻锤中生产 1 枚蒸汽核心，再领取当前版本的终章里程碑「第一枚蒸汽核心」。

设备共享同一材料库：每台设备在周期开始时扣输入、完成时入库输出；缺料会待机，不会扣不存在的材料。暂停会保留已经投入的当前周期，继续后接着跑；**切换配方则放弃当前周期已投入的原料**，界面会先要求确认。

## 项目结构

这是一个两模块的模块化单体，而不是微服务。规则内核不依赖 Spring，浏览器只是可替换的薄客户端。

```text
GTNH_PE/
├─ pom.xml                          Maven 父工程（Spring Boot 3.5.16 依赖管理）
├─ mvnw / mvnw.cmd                   Maven Wrapper
├─ game-core/                       纯 Java 21 规则内核 + JUnit
│  └─ src/main/java/com/gearbound/core/
│     ├─ content/                   时代/资源/行动/设备/配方/里程碑定义与校验
│     ├─ engine/                    GameEngine：推进、建造、换配方、领取里程碑
│     ├─ model/                     GameState、MachineState
│     └─ save/                      读档时的状态与内容目录交叉校验
├─ game-server/                     Spring Boot 适配层
│  ├─ src/main/java/com/gearbound/server/
│  │  ├─ api/                      REST 控制器、DTO、统一错误响应
│  │  ├─ config/                   GameProperties、时钟与引擎 Bean
│  │  ├─ game/                     GameService：会话时钟、离线报告、自动存档
│  │  └─ persistence/              SaveRepository 与 JSON 文件实现
│  └─ src/main/resources/
│     ├─ application.yml
│     └─ static/                   index.html / styles.css / app.js / favicon.svg
├─ docs/
│  ├─ design-overview.md           概要设计说明（含扩展指南）
│  ├─ adr/0001-stone-age-content-model.md  石器时代内容模型 ADR
│  ├─ design/stone-age.md          「荒野手作」对齐 GTNH 石器时代的设计与平衡草案
│  ├─ plans/wilderness-and-world-map.md  小任务拆分、进度与恢复面板
│  ├─ research/gtnh-stone-age-baseline.md  GTNH 石器时代基线调研
│  └─ images/                      README 使用的界面截图
├─ LICENSE
└─ README.md
```

## 设计要点

- **权威模拟在 Java 服务端**：浏览器只提交指令、展示状态；刷新或改窗口大小不会重算进度。
- **在线与离线只有一条推进路径**：`GameEngine.advance(state, elapsedMillis)` 是唯一的模拟入口。逐秒同步与一次补齐 8 小时走同一段代码，分块推进与一次性推进的结果相等。
- **离线规则一致**：最后一次成功同步之前的时间都算“离开”；真实离开时长决定是否封顶，结算时长为 `min(离开时长, 8 小时)`。所以“页面关了但服务还开着”和“服务也停了”不会得到两套结果。
- **内容驱动，不是按时代写分支**：引擎只认 `ContentCatalog`，没有 `if (age == BRONZE)` 之类的规则。新增时代是追加内容包和里程碑，不是修改 `GameEngine`。
- **单一存档、本地优先**：当前没有登录、多人、排行榜和云存档；`SaveRepository` 已抽象，未来可替换成 SQLite 或同步服务。
- **少量、可替换的图标**：现阶段用 emoji 占位，所有图标都是内容定义里的 `icon` 字符串，后续替换成 SVG/图标名不需要改业务规则。

完整的数据模型、时间算法、接口定义、存档策略、扩展示例与取舍见 [概要设计说明](docs/design-overview.md)。

## 长任务路线（规划中）

下一阶段是把「荒野手作」按 GTNH 石器时代细化，并在之后接入 PC 端 2D 开放世界地图。起手链、首套木/燧石工具、首轮炉火/研钵与焦炉联产/火把**已经上线**；其余石器内容（如勘探、冶炼炉）与 2D 世界尚未上线，按可暂停的小任务继续推进：

- [GTNH 石器时代基线调研](docs/research/gtnh-stone-age-baseline.md)：官方 Wiki 事实、版本与本地化取舍。
- [内容模型 ADR 0001](docs/adr/0001-stone-age-content-model.md)：工具、制作站、制作配方与多方块蓝图的数据模型和存档演进顺序。
- [荒野手作设计草案](docs/design/stone-age.md)：内容清单、系统缺口、首次解锁节奏、平衡公式、地图纵切和待确认决策。
- [长任务拆分与恢复面板](docs/plans/wilderness-and-world-map.md)：M0 / S / W / R 四轨任务、依赖、验收条件与暂停/继续协议。

恢复开发时先读计划页顶部“恢复面板”；当前已完成 **S1.1 内容模型骨架**、**S1.2 制作槽/存档 schema v2**、**S1.3 工具耐久/修理**、**S1.4 起手链与首套工具**、**S1.5 炉火/研钵/土层材料** 与 **S1.6 焦炉内容**，下一个任务是 **S1.7 勘探、矿点与矿物探测**。

## HTTP 接口摘要

`/api/**` 的成功响应均为 JSON；`GET /api/state` 返回 `StateResponse`，下列命令也返回同一结构，便于前端只维护一条 `applyState` 路径（首页 `/` 返回静态 HTML）。

| 方法与路径 | 请求体 | 作用 |
|---|---|---|
| `GET /api/catalog` | — | 内容目录、界面渲染数据、离线上限与版本 |
| `GET /api/state` | — | 结算到当前时刻的状态；可能携带待确认的 `offlineReport` |
| `POST /api/commands/select-action` | `{"actionId":"gather_wood"}` | 选择手工行动；切换会清空行动进度 |
| `POST /api/commands/select-crafting` | `{"recipeId":"knap_flint"}` | 选择制作站配方作为当前唯一制作任务 |
| `POST /api/commands/stop-crafting` | — | 停止当前制作任务；当前周期已扣投入不退回 |
| `POST /api/commands/repair-tool` | `{"toolId":"flint_axe"}` | 按工具配置的修理成本把已拥有且未满耐久的工具修到满耐久 |
| `POST /api/commands/build` | `{"buildingId":"kiln"}` | 扣除材料并新建一台设备实例 |
| `POST /api/commands/set-recipe` | `{"machineId":"smelter#1","recipeId":"smelt_tin"}` | 更换设备配方并重置该实例本轮进度 |
| `POST /api/commands/set-enabled` | `{"machineId":"kiln#1","enabled":false}` | 暂停或继续设备 |
| `POST /api/commands/claim-milestone` | `{"milestoneId":"bronze_age"}` | 领取达成条件的里程碑，可能推进时代 |
| `POST /api/commands/ack-offline-report` | — | 确认并关闭离线报告 |

`/api/state` 现同时返回 `activeCraftingId`、`craftingProgressMillis` 与 `toolDurability`；`/api/catalog` 返回 `tools`、`craftingStations`、`craftingRecipes` 与 `structureBlueprints`（这些列表已含起手、炉火与焦炉内容，结构蓝图当前为焦炉 3×3 蓝图）。

玩法错误返回 `{"code":"INSUFFICIENT_RESOURCES","message":"…中文说明…"}`；常见状态码为 `400`（请求无效）、`404`（对象不存在）、`409`（条件不满足或资源不足）。示例：

```json
{
  "code": "INSUFFICIENT_RESOURCES",
  "message": "建造「炭窑」的材料不足：石块还差 12、原木还差 8"
}
```

## 存档与恢复

默认写入 `./data/save.json`（相对于启动进程的工作目录），同目录保留上一个成功版本的 `save.json.bak`。写盘顺序是：写 `.tmp` → 备份旧档 → 原子替换。读取时会校验：

- 当前 `schemaVersion = 2`；读到 v1 存档时由 `LegacySaveV1 → SaveMigrations` 迁移并补齐新的制作/工具空状态，未知版本被拒绝并隔离；
- 所有时代、资源、行动、设备、配方、里程碑、工具与制作配方 ID 都存在于当前内容目录；
- 资源不为负且不超过 `long` 安全上限；库存不超过累计产出；
- 设备数量不超过上限，配方属于对应设备且已解锁，进度不超过周期；
- 当前制作配方、制作站与所需建筑有效，制作进度不超过周期；工具耐久在允许范围内；
- 已领取里程碑与当前时代一致。

解析或校验失败时，原文件会先被改名为 `save.corrupt-<时间戳>.json` 保留，然后才创建新游戏，不会静默覆盖坏档。恢复可手工把 `.bak` 复制回 `save.json`。**不要同时运行两个进程指向同一个存档。**

## 当前边界与下一步

这一阶段刻意保持小：

- 仅支持 PC 桌面浏览器（建议视口 1024×768 及以上），不提供手机/平板布局或原生 App；
- 单玩家、单存档槽、单进程；没有登录、权限、云同步或导入导出；
- 所有设备共享一个材料库，暂无独立输入/输出仓、管道拓扑、电力网络、仓储上限和物流优先级；
- 蒸汽暂时是普通资源计数；锅炉和用汽设备按共享库存竞争；
- 手工行动尚无技能等级或随机事件；采集工具要求、耐久与修理引擎已具备，但内置内容还没有工具来源与正式石器配方，里程碑仍是当前唯一的任务形式；
- 数值是用于验证流程的可玩原型，不是最终平衡；
- emoji 是占位方案；不是 GTNH 或梅尔沃放置的美术、文本或数据复刻。

后续工作按照 [长任务拆分与恢复面板](docs/plans/wilderness-and-world-map.md) 执行：先完成石器时代内容纵切与平衡，再做 2D 世界地图最小纵切；更远的任务包括食物/农场、研究、物流网络、多存档与正式美术。

## 许可

项目使用 MIT 许可，见 [LICENSE](LICENSE)。梅尔沃放置（Melvor Idle）与 GTNH 仅作为类型、界面节奏和长流程设计方向的参考；本项目不包含它们的素材或文本。

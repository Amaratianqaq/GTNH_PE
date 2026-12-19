# GMNH Desktop（Java 21 + Swing/Java2D）

GMNH 的独立桌面客户端，不依赖网页、浏览器、Spring 服务或局域网，直接以 Java 窗口运行。

> 当前状态（2026-12-19，第二次桌面迭代 + 第 7³ 检视更正）：操作改为 **Minecraft 风格的第一/第三人称 + 连续移动**。右侧栏是 **ASCII 地图在上、旧的 7×7×7 局部等距检视（“摄像机视角”本体）在下**。该局部视角拖动旋转，可按 X/Y/Z 轴按层剖切机器内部；**默认只读，点击“编辑：关（只读）”切换为“编辑：开（可改动世界）”之后才能在该视角左键挖/右键放**。

主视图（第一人称）：

![Java 桌面版第一人称主视图](screenshots/desktop-minecraft-perspective.png)

第三人称背后视角与玩家角色：

![Java 桌面版第三人称视角](screenshots/desktop-third-person.png)

右侧 7×7×7 局部检视的剖切示例（X 轴、只保留 x≤3，并切换到可编辑）：

![7³ 局部检视剖切示例](screenshots/desktop-iso-inspect-cutaway.png)

内容表页：

![Java 桌面版内容表](screenshots/desktop-content.png)

## 运行

要求 Java 21：

```powershell
java -jar F:\GMNH\gmnh-desktop\target\gmnh-desktop-0.1.0-SNAPSHOT.jar
```

或运行 [`run-gmnh.cmd`](run-gmnh.cmd)。构建：

```powershell
mvn -f F:\GMNH\gmnh-desktop\pom.xml test
mvn -f F:\GMNH\gmnh-desktop\pom.xml package
```

自动窗口截图（Swing 自身绘制，不抓屏，不会被其他窗口遮挡）：

```powershell
java -jar gmnh-desktop-0.1.0-SNAPSHOT.jar --screenshot screenshots\desktop-minecraft-perspective.png
java -jar gmnh-desktop-0.1.0-SNAPSHOT.jar --view third_back --screenshot screenshots\desktop-third-person.png
java -jar gmnh-desktop-0.1.0-SNAPSHOT.jar --tab tables --screenshot screenshots\desktop-content.png
```

## 操作（按 Minecraft 基础操作）

| 操作 | 行为 |
|---|---|
| 点击主视图 / `F` | 捕获鼠标（Swing 用 `java.awt.Robot` 把鼠标居中并隐藏光标，无边界）。捕获时鼠标移动即转视角。`Esc` 或 `F` 释放鼠标 |
| 鼠标右移 / 左移 | 视角向右 / 左转（第一人称语义；yaw 增加 / 减少） |
| 鼠标上移 / 下移 | 抬头 / 低头（pitch 增加 / 减少；范围 ±89°） |
| 按住 `W/A/S/D` | 连续移动；相对当前水平朝向（W=前、S=后、D=右、A=左），不是格子步进 |
| `Ctrl` | 按住时冲刺速度 ×1.3 |
| `Shift` | 按住时潜行减速 ×0.3（当前不包含防坠边） |
| `Space` | 在支撑面上跳跃，最高约 **1.15 格**（留出水平位移时间，能稳定跳上 1 格高台阶，仍不能跳上 2 格）；按住时落地后可再次起跳 |
| 正在下落 | 连续重力（g=32 格/秒²）向下加速，直到与地面/方块 AABB 碰撞 |
| 鼠标左键（鼠标已捕获） | 用屏幕中心准星射线（voxel DDA，6 格）挖掉命中方块；物品表有对应物品则 +1 |
| 鼠标右键（鼠标已捕获） | 在准星命中面的法线外侧一格放置**当前手持物品**对应的 `placeBlock` 并 −1 |
| 滚轮 | 捕获鼠标时切换物品栏槽位 |
| `1–9` / 点击物品栏槽 | 选择手持槽位 |
| `Shift` + 点击物品栏槽 | 整组移到背包（同物品可合并） |
| 点击背包中带物品的槽 | 整组移回物品栏并自动选中 |
| `E` | 展开/收起背包（侧栏默认收起背包以给 camera view 留空间） |
| `F5` | 视角循环：**第一人称 → 第三人称·背后 → 第三人称·正面 → 第一人称** |
| 右侧 7³ 局部检视中拖动 | 旋转局部等距视角（向上拖=抬高俯角；主视图的 F5 不影响该小视角） |
| 右侧“剖切：关”按钮 | 循环 **关 → X → Y → Z → 关**；选轴时默认切到层3，立即显示机器内部的切面；剖切只影响显示不改世界 |
| “层−/层+”按钮或局部视图滚轮 | 改变剖切保留层 0..6（只显示该轴坐标 ≤ 层的方块；6=整轴可见，0=只留最底层）；X/Y/Z 可切换剖切方向 |
| 右侧“编辑：关（只读）”按钮 | **默认只读**；点击切换“编辑：开（可改动世界）”后，局部 7³ 视角才允许左键挖 / 右键在所选面外侧放当前手持方块；再点恢复只读 |
| 右侧“回正”按钮 | 重置局部 7³ 检视的 yaw/俯角（不影响主视图） |
| `[` / `]` 或 `Z−` / `Z+` | 切换右上只读 ASCII 总览的 Z 层（玩家 `@` 按当前位置的整数格显示） |
| “在西南方放置测试石窑” | 用注册的 `stone_kiln` 模式盖章并四向检测（验收按钮，不扣库存） |

### 视角与显示

- **主视图**：真实透视投影的 Minecraft 式相机，视距 48 格，当前 32×24×8 世界全部在视距内，不再只显示玩家周围 7×7×7。只投影暴露的方块面并按相机距离排序；带顶/侧面明暗、选中方块线框、中心准星和天空渐变。
- **渲染优化与近裁剪（本次修复）**：`PerspectiveRenderer` 只在世界修改后重建“暴露面缓存”（六邻格非固体的面；`StoneWorld.revision` 控制失效），不再每帧全图扫面；每帧再做背面剔除、保守视锥剔除；玩家/相机附近的面对近平面 `z=0.05` 用 Sutherland–Hodgman **裁剪多边形**后投影，而不是任何一个角在相机后就丢弃整张面（修复贴墙/低头时近处方块消失）。修正了缓存版背面剔除的符号（`faceCenter-camera` 与法线点积 <0 才朝向相机）。只绘制朝向相机的可见面，面隐藏于实心邻格时不入缓存、不在视锥内不投影。
- **第一人称**：镜头在玩家眼睛（脚底+1.62 格），无角色模型。
- **第三人称**：镜头从眼睛沿视线的后方/前方回退最多 4.2 格（遇实体会回退到不穿入方块的位置），并渲染一个方块风格的玩家角色（头/身体/腿/手臂）。F5 的三个状态循环与 Minecraft 一致。
- **鼠标交互**：左/右键的挖掘和放置使用从眼睛出发、沿视线方向的体素 DDA 射线（reach 6），中心准星命中的方块有黄色线框；不依赖旧的多边形鼠标悬停。鼠标未捕获时点击主视图会先捕获鼠标。
- **右侧栏**：最上面是 32×24 的只读 **ASCII 地图**（当前 Z 层）；其正下方是 **局部 7×7×7 等距检视**（旧“摄像机视角”本体，以玩家所在格为中心的局部立方体，**不是**主视角缩略图，也不是固定的第三人称背后）。再下面是物品栏/背包；玩家坐标/状态等移到底部状态条。
- **7³ 局部检视 / 剖切 / 编辑**：`IsoInspectPanel` 使用 `IsometricRenderer`（真等距、720×620 逻辑画布，缩放进 300×192 小画布）。**默认只读**：拖动旋转、剖切、悬停高亮但点击不改世界。`剖切：关` 循环 X/Y/Z；`层−/层+` 或滚轮把显示范围改为 `x/y/z ≤ layer`（0..6）。剖切在渲染时把被切掉的块当空气，因此会**生成并绘制真实内部切面**（`IsometricRenderer.setCut()`），适用于拆开石窑/机器外壳查看内部；`编辑：开` 后左键挖（+物品）/右键沿法线放当前手持方块（−1），仍通过 `GameSession.mineIsoFace/placeIsoFace` 走同一套库存、多方块扫描与 AABB 防占用逻辑。退出编辑或重新进入默认只读。

## 连续玩家坐标与碰撞

- 玩家位置 `playerX/playerY/playerZ` 现在是 `double` 脚底中心；初始出生脚底中心 `(16.50, 12.50, 4.00)`。方块仍是整数网格，但玩家可以在格子内部有任意小数坐标。
- 玩家 AABB：宽/深 0.6、高 1.8（半宽 0.3），眼睛高度 1.62。
- `StoneWorld.collidesPlayerAt(x,y,z)` 检查 AABB 与固体方块/世界边界；水平移动按 X、Y 轴分离并二分到接触点，所以可以沿墙滑动，同时不会从斜对角缝隙穿墙；垂直方向同样按 AABB 碰撞。
- 速度：行走 4.3 格/秒，加速度平滑（`1-exp(-18dt)`）；`Ctrl` 冲刺 ×1.3、`Shift` 潜行 ×0.3。
- 重力：每帧积分 `z += v*dt - 0.5*g*dt²`，`v -= g*dt`（g=32）；跳跃初速度 `sqrt(2*g*1.15)≈8.58` 格/秒，最高约 1.15 格；这 0.15 格余量让 40Hz 主循环也能在顶点附近横向跨过 0.2 格间距，稳定跳上 1 格高台阶。落地时 AABB 贴地、`onGround=true`、`vz=0`。此前的 1.00 恰好顶点会在 40Hz 下只有极短一帧可横向移动，实际跳不上 1 格台阶。
- 方块编辑后仍会 `MultiblockEngine.scan()`；左键拾取、右键放置和 `Inventory`（9+27 槽、堆叠/合并/交换）沿用已经迁移到 Java 的逻辑。

## 已迁移内容（不变）

`src/main/resources/content/` 是从网页纵切种子导出的 UTF-8 JSON，ID/名称/数值保持同一批：

- **29 个方块** — `blocks.json`
- **16 个物品** — `items.json`（stackSize、placeBlock 等）
- **9 个配方** — `recipes.json`
- **1 个石窑多方块** — `multiblocks.json`（3×3×3，四向检测、minimums、minBlockCounts）

初始示例物品：物品栏 `stone16 / machine_casing4 / glass4 / stone_bricks8`；背包 `coal8 / iron_ore4 / oak_log4`。

## 模块结构

```
gmnh-desktop/
  pom.xml
  run-gmnh.cmd
  src/main/java/com/gmnh/desktop/
    GmnhDesktopMain.java
    content/ContentDefs.java, ContentRegistry.java, NormalizedMultiblock.java, MultiblockEngine.java
    world/StoneWorld.java               # double 玩家位置 + AABB 碰撞
    game/Inventory.java, GameSession.java  # 连续物理、DDA 目标、挖/放/石窑
    render/PerspectiveRenderer.java     # 第一/第三人称透视、整世界投影、玩家角色
    render/IsometricRenderer.java       # 右侧 7×7×7 局部检视 + X/Y/Z 层剖切
    ui/DesktopAppFrame.java, PreviewPanel.java, IsoInspectPanel.java,
       AsciiMapPanel.java, InventoryPanel.java, ContentBrowserPanel.java, UiKit.java
  src/main/resources/content/*.json
  src/test/java/com/gmnh/desktop/CoreMigrationTest.java
  screenshots/desktop-minecraft-perspective.png, desktop-third-person.png, desktop-iso-inspect-cutaway.png, desktop-content.png
```

## 已跑验证（第二次桌面迭代）

- `mvn -f gmnh-desktop/pom.xml test` → **11/11 JUnit 通过**：
  - 内容仍为 29 方块 / 16 物品 / 9 配方 / 1 石窑，引用校验通过；
  - 世界初始 `(16.5,12.5,4.0)`、stone 3204 / air 2940；AABB 正常站立/一沉入石头即碰；
  - 两块垂直石墙夹住的斜向不能穿过（连续 AABB）；清掉墙后同一方向可继续；
  - Inventory 的堆叠、选中消耗、同物品合并、不同物品交换；
  - 连续 120Hz 跳跃：最高点与地面差 ≈1.15 格（>1.0 且 <1.4，够1格不够2格），落地后 `onGround=true`、回 z=4；
  - **40Hz（25ms 主计时器步长）按住 W + 第一帧 Space**：玩家越过一格高台阶并被台阶支撑，`stoodOnStep=true`、脚底 z≈5，确认不再“跳不上 1 格高方块”；
  - 挖空 z1..3 后连续自由落体到 z=1.00 的下一固体面并停住；
  - 透视渲染器：第一/第三人称三种模式可切换、渲染无异常、右移鼠标 yaw 增/上移 pitch 增、向下看能 DDA 命中石头；
  - **近裁剪/面缓存回归**：紧贴 3 格高石柱并低头（pitch −55°）渲染时 `nearClippedLastRender=true`，说明有近平面部分遮挡的面被裁剪后继续绘制而不是整面丢弃；连续再渲染仍命中；世界编辑后缓存失效且仍能 DDA 命中目标；
  - `IsometricRenderer.setCut(X,3)` 后可见面数减少且切面上出现 +x 内部面（剖切只改显示，不改世界）；`IsoInspectPanel` 默认 `editEnabled=false`（只读）；`GameSession.placeIsoFace()` 能把选中的 glass 放到局部视角命中的面外侧；
  - 石窑 stamp 四向检测仍 found=1；选中物品栏第 3 格 glass 后右键放置玻璃、数量 4→3，再左键挖回 4。
- `mvn package` 生成 fat-jar；`--screenshot` 成功输出第一人称/第三人称/内容表图片（见上）。
- `java -jar ... --view third_back` 正常显示角色背面与完整世界（图见上）。
- 实际桌面窗口交互冒烟（上一轮）：`F5` 切换第三人称、按住 `W` 0.7秒坐标连续变为 `(18.90,10.30,4.00)`、按 `Space` 后约180ms为 `(18.90,10.30,4.35)·空中`；按 `F` 捕获鼠标后移动指针 yaw 315°→318°、pitch −20°→−10.4°。
- 剖切截图由 `java -jar ... --iso-cut X --iso-layer 3 --iso-edit --screenshot screenshots\desktop-iso-inspect-cutaway.png` 生成：局部检视显示右侧切面与 x≤3 标签，编辑按钮显示“编辑：开（可改动世界）”；不带 `--iso-edit` 的默认截图显示“编辑：关（只读）”。

## 当前边界 / 下一步

- 这是 **Minecraft 基础操作**，不是完整 Minecraft：没有潜行防坠边、自动上台阶、冲刺跳跃/游泳、饥饿、生命、掉落物实体、合成执行、机器运行、网络、存档或音效。
- 第三人称相机只是沿视线回退并逐点避障，没有完整相机碰撞体积；角色是方块模型，没有动画。
- 鼠标捕获依赖 `Robot` 和可交互桌面会话；headless 仅能跑非 UI JUnit。
- 旧的 `IsometricRenderer` / 网页纵切 / `game-core` / `game-server` 仍保留作迁移输入与对照；桌面版运行时不依赖它们，根 `pom.xml` 也未改动。`gmnh-desktop` 是独立 `groupId com.gmnh` 的 Maven 项目。
- 搜索别名表未迁移；旧模块尚未删除；安装器（jpackage）未做。

后续顺序建议：存档/设置 → 合成配方执行 → 机器/多方块运行 → 物品掉落与拾取 → 安装器。

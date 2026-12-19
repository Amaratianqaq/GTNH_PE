# GMNH 方向原型

这些是 2026-12-19 为 G5（局部立方体的 ASCII 表现）做的独立小样，不是生产代码，也不代表 G8 技术栈选择。按迭代顺序：

1. [ascii-cube](ascii-cube/README.md) — **v1 连续体素射线 + 明暗/边缘提亮**。主创反馈“很模糊”、旋转后难辨方位 → **不采用**，保留作对照。
2. `ascii-cube-tiled` — **v2 逐格邻接边界贴片**。在 v1 射线命中结果上按邻接关系覆写 `+ - | / \`；边界仍会逐格抖动、字形过密 → 中间失败实验，保留作对照（无单独 README，打开 `index.html` 可看）。
3. [ascii-cube-iso](ascii-cube-iso/README.md) — **v3 等距规则字形面贴片**。当前待评审方案：将固定形状的字形贴片（边界 + 材质）贴到隐形的等距方块面上；先量化到 4 个 90° 朝向。截图见 [canvas-default.png](ascii-cube-iso/screenshots/canvas-default.png)。
4. [ascii-cube-8dir](ascii-cube-8dir/README.md) — **v4 8向 + 阴影色阶**。在 v3 字形贴片上增加 4 个正面两面朝向（与 4 个等距三面交替成 45° 一档），并按面朝向/高度加阴影色变；当前待评审方案。截图见 [canvas-default.png](ascii-cube-8dir/screenshots/canvas-default.png) 与 `screenshots/direction-1.png` … `direction-7.png`。
5. [ascii-cube-12dir](ascii-cube-12dir/README.md) — **v5 12个非轴向三面视角 + 阴影色阶**。按主创澄清，16个22.5°方位去掉4个正轴向（0/90/180/270°，只能看到平面网格）后余下12个：4个v3等距三面 + 8个偏斜三面（都用顶面+两侧面）。截图见 [canvas-default.png](ascii-cube-12dir/screenshots/canvas-default.png) 与 `screenshots/direction-1.png`、`direction-2.png` 等。
6. [ascii-cube-16dir](ascii-cube-16dir/README.md) — **v6 16方位全三面 + 阴影色阶**。按主创要求加回3/6/9/12正轴向，并把这4个角度改成“近正面三面”（7格宽正面 + 3格宽窄侧面），其余沿用对称/偏斜三面；16个22.5°方位逐档连续，全部可见8类符号。截图见 [direction-2.png](ascii-cube-16dir/screenshots/direction-2.png)（90°近正面三面）与 [canvas-default.png](ascii-cube-16dir/screenshots/canvas-default.png)。
7. [isometric-pixel](isometric-pixel/README.md) — **v8 真等距像素预览 + 全角度 yaw（当前最新）**。主屏保持 ASCII 2D 切片，立体预览是纯色方块面+深色轮廓+像素纹理的 3D 正投影；比例修正为正等轴测（俯角 asin(1/√3)、单位立方体轮廓正六边形），yaw 连续可旋转。截图见 [canvas-yaw-n45.png](isometric-pixel/screenshots/canvas-yaw-n45.png)。
8. [gameplay-slice](gameplay-slice/README.md) — **玩法纵切 01（当前）：石世界 + 统一内容表 + 多方块注册器**。29 方块库搜索、16 物品/9 配方/1 石窑结构统一 `GameTables`；3×3×3 石窑支持四向旋转检测、输入/输出/能源舱口与最少结构方块；32×24×8 石地图可移动/挖放，真等距像素预览实时跟随。截图见 [game-initial.png](gameplay-slice/screenshots/game-initial.png)、[tables.png](gameplay-slice/screenshots/tables.png)。

前两个目录无需依赖；每个原型都能直接用 Chrome/Edge 打开 `index.html`。`verify.cjs` 是可选的无头截图与统计脚本（需要单独安装 Playwright，不属于原型运行时）。

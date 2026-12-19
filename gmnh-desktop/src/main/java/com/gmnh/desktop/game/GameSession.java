package com.gmnh.desktop.game;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.content.ContentRegistry;
import com.gmnh.desktop.content.MultiblockEngine;
import com.gmnh.desktop.content.NormalizedMultiblock;
import com.gmnh.desktop.render.IsometricRenderer;
import com.gmnh.desktop.render.PerspectiveRenderer;
import com.gmnh.desktop.world.StoneWorld;

import java.util.List;
import java.util.Locale;

/**
 * 桌面版玩法核心（Minecraft 风格连续操作）：
 * 玩家是 double 坐标的 AABB，W/A/S/D 连续移动，Space 跳跃，重力连续积分，碰撞按轴分离滑动。
 * 3D 交互使用中心准星的 voxel DDA 射线。
 */
public final class GameSession {
    public record MoveInput(double forward, double strafe, boolean jump, boolean sprint, boolean sneak) {
        public static final MoveInput NONE = new MoveInput(0, 0, false, false, false);
    }
    public static final double GRAVITY = 32.0;
    // 略高于1格（约1.15）才能像 Minecraft 一样在顶点附近留下足够水平时间，稳定跳上1格高台阶；仍跳不上2格。
    public static final double JUMP_HEIGHT = 1.15;
    public static final double JUMP_SPEED = Math.sqrt(2 * GRAVITY * JUMP_HEIGHT);
    public static final double WALK_SPEED = 4.3;
    public static final double SPRINT_MULT = 1.3;
    public static final double SNEAK_MULT = 0.3;
    public static final double MAX_DT = 0.05;

    public final ContentRegistry content;
    public StoneWorld world;
    public Inventory inventory;
    public final PerspectiveRenderer renderer;
    public List<MultiblockEngine.CheckResult> found = List.of();
    public int viewZ;
    public boolean onGround = true;
    public double velocityX, velocityY, velocityZ;
    private long lastTickMs = System.currentTimeMillis();
    private String message = "";

    public GameSession(ContentRegistry content) {
        this.content = content;
        this.world = new StoneWorld(content);
        this.inventory = startingInventory();
        this.renderer = new PerspectiveRenderer(content);
        this.renderer.setWorld(world);
        this.viewZ = world.tileZ();
        afterEdit();
    }

    private Inventory startingInventory() {
        Inventory inv = new Inventory(content);
        inv.setSlot(0, "stone", 16);
        inv.setSlot(1, "machine_casing", 4);
        inv.setSlot(2, "glass", 4);
        inv.setSlot(3, "stone_bricks", 8);
        inv.setSlot(9, "coal", 8);
        inv.setSlot(10, "iron_ore", 4);
        inv.setSlot(11, "oak_log", 4);
        inv.select(0);
        return inv;
    }

    public String message() { return message; }
    public void say(String text) { message = text; }
    private String playerText() { return String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", world.playerX, world.playerY, world.playerZ); }
    private String blockName(String id) { ContentDefs.BlockDef d = content.getBlock(id); return d == null ? String.valueOf(id) : d.name(); }
    private String itemName(String id) { ContentDefs.ItemDef d = content.getItem(id); return d == null ? id : d.name(); }

    /** 方块被编辑后调用：重新扫描多方块并更新准星目标。 */
    private void afterEdit() {
        found = MultiblockEngine.scan(content, world);
        renderer.updateTarget();
    }
    public void refreshTarget() { renderer.updateTarget(); }

    public void resetEverything() {
        world = new StoneWorld(content);
        inventory = startingInventory();
        viewZ = world.tileZ();
        onGround = true; velocityX = velocityY = velocityZ = 0;
        renderer.setWorld(world);
        renderer.resetView();
        afterEdit();
        say("地图、物品栏与背包已重置：32×24×8 石地图；玩家脚底中心在出生方块中心 (16.50, 12.50, 4.00)。");
    }

    /** UI 的连续时钟入口（约每 20ms 调用一次）。 */
    public boolean advance(long nowMs, MoveInput input) {
        double dt = Math.max(0, Math.min(MAX_DT, (nowMs - lastTickMs) / 1000.0));
        lastTickMs = nowMs;
        return advanceDt(dt, input);
    }
    /** 测试/固定步长入口，dt 秒（≤0.05）。 */
    public boolean step(double dt, MoveInput input) {
        return advanceDt(Math.max(0, Math.min(MAX_DT, dt)), input);
    }

    private boolean advanceDt(double dt, MoveInput input) {
        if (dt <= 0) { renderer.updateTarget(); return false; }
        double ox = world.playerX, oy = world.playerY, oz = world.playerZ;
        boolean moved = false;
        if (input.jump() && onGround) { velocityZ = JUMP_SPEED; onGround = false; moved = true; }
        double yr = Math.toRadians(renderer.yaw());
        double fx = Math.cos(yr), fy = Math.sin(yr), rx = -Math.sin(yr), ry = Math.cos(yr);
        double wx = fx * input.forward() + rx * input.strafe();
        double wy = fy * input.forward() + ry * input.strafe();
        double wlen = Math.hypot(wx, wy);
        if (wlen > 1) { wx /= wlen; wy /= wlen; }
        double speed = WALK_SPEED * (input.sprint() ? SPRINT_MULT : 1.0) * (input.sneak() ? SNEAK_MULT : 1.0);
        double targetVx = wx * speed, targetVy = wy * speed;
        double alpha = 1 - Math.exp(-dt * 18);
        velocityX += (targetVx - velocityX) * alpha;
        velocityY += (targetVy - velocityY) * alpha;
        if (Math.abs(velocityX) < 0.0001) velocityX = 0;
        if (Math.abs(velocityY) < 0.0001) velocityY = 0;
        if (moveAxis(true, velocityX * dt)) moved = true;
        if (moveAxis(false, velocityY * dt)) moved = true;

        // 连续重力积分：位移 = v*dt - 0.5*g*dt²，再更新速度（精确的抛体运动）。
        double dz = velocityZ * dt - 0.5 * GRAVITY * dt * dt;
        velocityZ -= GRAVITY * dt;
        if (velocityZ < -78.4) velocityZ = -78.4;
        if (dz != 0) {
            double nextZ = world.playerZ + dz;
            if (!world.collidesPlayerAt(world.playerX, world.playerY, nextZ)) {
                world.playerZ = nextZ;
                onGround = false;
            } else {
                double lo = 0, hi = 1;
                for (int i = 0; i < 24; i++) {
                    double mid = (lo + hi) / 2;
                    if (!world.collidesPlayerAt(world.playerX, world.playerY, world.playerZ + dz * mid)) lo = mid; else hi = mid;
                }
                world.playerZ += dz * lo;
                onGround = dz < 0;
                velocityZ = 0;
            }
        }
        moved |= Math.abs(world.playerX - ox) > 1e-9 || Math.abs(world.playerY - oy) > 1e-9 || Math.abs(world.playerZ - oz) > 1e-9;
        renderer.updateTarget();
        return moved;
    }

    /** 单轴 AABB 碰撞：沿 X 或 Y 移动，遇阻则二分到接触点并清零该轴速度（可沿墙滑动）。 */
    private boolean moveAxis(boolean xAxis, double d) {
        if (d == 0) return false;
        double nx = world.playerX + (xAxis ? d : 0), ny = world.playerY + (xAxis ? 0 : d);
        if (!world.collidesPlayerAt(nx, ny, world.playerZ)) { world.playerX = nx; world.playerY = ny; return true; }
        double lo = 0, hi = 1;
        for (int i = 0; i < 24; i++) {
            double mid = (lo + hi) / 2;
            double tx = world.playerX + (xAxis ? d * mid : 0), ty = world.playerY + (xAxis ? 0 : d * mid);
            if (!world.collidesPlayerAt(tx, ty, world.playerZ)) lo = mid; else hi = mid;
        }
        double moved = Math.abs(d * lo);
        if (xAxis) { world.playerX += d * lo; velocityX = 0; } else { world.playerY += d * lo; velocityY = 0; }
        return moved > 1e-9;
    }

    public String targetText() {
        PerspectiveRenderer.BlockHit h = renderer.target();
        if (h == null) return "准星未对准方块…（把视角移到 6 格内的方块面上）";
        String axis = h.nx() != 0 ? "x" : (h.ny() != 0 ? "y" : "z");
        int nv = h.nx() != 0 ? h.nx() : (h.ny() != 0 ? h.ny() : h.nz());
        String sign = nv > 0 ? "+" : "−";
        return "准星目标：" + blockName(world.getBlock(h.x(), h.y(), h.z())) + " (" + h.x() + "," + h.y() + "," + h.z() + ") · 面 " + sign + axis + " · 左键挖 / 右键在外侧放当前手持方块";
    }

    /** 左键：挖掉准星命中的方块，对应物品 +1。 */
    public boolean mineTarget() {
        PerspectiveRenderer.BlockHit hit = renderer.updateTarget();
        if (hit == null) { say("准星未对准方块；把准星移到 6 格内的方块面上再左键。"); return false; }
        return mineBlockAt(hit.x(), hit.y(), hit.z());
    }
    private boolean mineBlockAt(int x, int y, int z) {
        String id = world.getBlock(x, y, z);
        if (id == null || "air".equals(id)) { say("这里已经是空气。"); return false; }
        String itemId = content.itemForBlock(id);
        if (itemId == null) { say("(" + x + "," + y + "," + z + ") 的 " + blockName(id) + " 没有对应物品，暂时不能拾取。"); return false; }
        int leftover = inventory.add(itemId, 1);
        if (leftover > 0) { say("物品栏与背包都满了，无法拾取 " + itemName(itemId) + "。"); return false; }
        world.setBlock(x, y, z, "air");
        afterEdit();
        say("挖掉 " + blockName(id) + " (" + x + "," + y + "," + z + ")，获得 " + itemName(itemId) + " ×1（总数 " + inventory.count(itemId) + "）。");
        return true;
    }

    /** 右键：沿准星命中面的法线外侧一格放当前手持物品的 placeBlock。 */
    public boolean placeTarget() {
        PerspectiveRenderer.BlockHit hit = renderer.updateTarget();
        if (hit == null) { say("准星未对准方块；把准星移到 6 格内的方块面上再右键。"); return false; }
        int tx = hit.x() + hit.nx(), ty = hit.y() + hit.ny(), tz = hit.z() + hit.nz();
        return placeBlockAt(tx, ty, tz);
    }
    private boolean placeBlockAt(int tx, int ty, int tz) {
        if (!world.inBounds(tx, ty, tz)) { say("这个面的外侧超出了世界边界。"); return false; }
        Inventory.Slot slot = inventory.selectedSlot();
        if (slot == null) { say("当前物品栏槽是空的：先按 1–9 或在物品栏点一个槽选择手持物品。"); return false; }
        ContentDefs.ItemDef def = content.getItem(slot.itemId);
        String placeBlock = def == null ? null : def.placeBlock();
        if (placeBlock == null) { say("当前手持 " + itemName(slot.itemId) + " 不是可放置方块物品。"); return false; }
        if (!"air".equals(world.getBlock(tx, ty, tz))) { say("这个面的外侧不是空气，不能放置。"); return false; }
        if (world.playerIntersectsBlock(tx, ty, tz)) { say("不能把方块放进玩家身体占据的空间。"); return false; }
        world.setBlock(tx, ty, tz, placeBlock);
        inventory.consumeSelected(1);
        afterEdit();
        Inventory.Slot after = inventory.selectedSlot();
        say("右键：在 (" + tx + "," + ty + "," + tz + ") 放置 " + blockName(placeBlock) + "；第 " + (inventory.selected() + 1) + " 格剩 " + (after == null ? 0 : after.count) + "。");
        return true;
    }

    /** 局部 7³ 剖切检视视角中的点击：位置由该视角自己的 volume 局部坐标换算到世界坐标。 */
    public boolean mineIsoFace(StoneWorld.Volume volume, IsometricRenderer.Face face) {
        if (face == null) { say("局部检视视角中光标下没有方块面。"); return false; }
        return mineBlockAt(volume.originX() + face.lx(), volume.originY() + face.ly(), volume.originZ() + face.lz());
    }
    public boolean placeIsoFace(StoneWorld.Volume volume, IsometricRenderer.Face face) {
        if (face == null) { say("局部检视视角中光标下没有方块面。"); return false; }
        return placeBlockAt(volume.originX() + face.lx() + face.nx(), volume.originY() + face.ly() + face.ny(), volume.originZ() + face.lz() + face.nz());
    }

    public boolean stampKiln() {
        NormalizedMultiblock def = content.getMultiblock("stone_kiln");
        if (def == null) { say("缺少 stone_kiln 定义。"); return false; }
        MultiblockEngine.CheckResult res = MultiblockEngine.stamp(content, world, def, new NormalizedMultiblock.Pos(13, 17, 4), 0);
        afterEdit();
        if (res.ok()) say("测试石窑已成形：结构方块 " + res.counts().getOrDefault("structure", 0) + "、控制器 1、物品输入/输出/能源输入各 1、空腔 1（只用于验收，不扣库存）。");
        else say("测试石窑放置后检测失败：" + (res.failures().isEmpty() ? "unknown" : res.failures().get(0).detail()));
        return res.ok();
    }
}

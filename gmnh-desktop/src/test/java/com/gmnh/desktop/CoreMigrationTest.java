package com.gmnh.desktop;

import com.gmnh.desktop.content.ContentRegistry;
import com.gmnh.desktop.content.NormalizedMultiblock;
import com.gmnh.desktop.game.GameSession;
import com.gmnh.desktop.game.Inventory;
import com.gmnh.desktop.render.IsometricRenderer;
import com.gmnh.desktop.render.PerspectiveRenderer;
import com.gmnh.desktop.world.StoneWorld;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.*;

class CoreMigrationTest {
    private final ContentRegistry content = ContentRegistry.loadDefault();

    @Test void contentSeedsMatchTheWebPrototype() {
        ContentRegistry.Summary s = content.summary();
        assertEquals(29, s.blocks());
        assertEquals(16, s.items());
        assertEquals(9, s.recipes());
        assertEquals(1, s.multiblocks());
        assertEquals("石头", content.getBlock("stone").name());
        assertEquals(99, content.getItem("stone").stackSize());
        assertEquals("stone", content.getItem("stone").placeBlock());
        assertEquals("crafting_table", content.getRecipe("craft_stone_bricks").station());
        assertTrue(content.allRecipes().stream().anyMatch(r -> "stone_kiln".equals(r.station())));
        NormalizedMultiblock kiln = content.getMultiblock("stone_kiln");
        assertNotNull(kiln);
        assertEquals(3, kiln.width); assertEquals(3, kiln.depth); assertEquals(3, kiln.height);
        assertEquals(new NormalizedMultiblock.Pos(0, 2, 1), kiln.controller);
        assertTrue(kiln.controllerBlockIds.contains("stone_kiln_controller"));
        assertTrue(content.searchBlocks("石头", "", "", true, 20).stream().anyMatch(b -> b.id().equals("stone")));
        assertTrue(content.searchBlocks("hatch energy", "", "", true, 30).stream().anyMatch(b -> b.id().equals("hatch_energy_input")));
        assertTrue(content.searchBlocks("流体 输入", "", "", true, 30).stream().anyMatch(b -> b.id().equals("hatch_fluid_input")));
    }

    @Test void worldMatchesSeedAndUsesContinuousAabbCollision() {
        StoneWorld w = new StoneWorld(content);
        assertEquals(16.5, w.playerX, 1e-9); assertEquals(12.5, w.playerY, 1e-9); assertEquals(4.0, w.playerZ, 1e-9);
        assertEquals(3204, w.countBlock("stone"));
        assertEquals(2940, w.countBlock("air"));
        assertFalse(w.collidesPlayerAt(w.playerX, w.playerY, w.playerZ)); // 站在 z=3 石头顶面
        assertTrue(w.collidesPlayerAt(w.playerX, w.playerY, w.playerZ - 0.01)); // 下沉进入石头 → 碰撞
        assertTrue(w.collidesPlayerAt(w.playerX, w.playerY, 3.0)); // 身体在实心方块内
        // 玩家不再必然在方块中心：同一格内的连续小数位置保持合法（不碰实体）。
        assertFalse(w.collidesPlayerAt(16.63, 12.37, 4.0));
        // 玩家 AABB 占空间内不能放方块。
        assertTrue(w.playerIntersectsBlock(16, 12, 4));
        assertTrue(w.playerIntersectsBlock(16, 12, 5)); // 头部高度 1.8
        assertFalse(w.playerIntersectsBlock(18, 12, 4));
    }

    @Test void diagonalAabbBlockedByCorner() {
        // 用 AABB 的真实连续物理测试：两块正交相邻石头夹住的角落不能穿过去。
        GameSession s = new GameSession(content);
        StoneWorld w = s.world;
        double ox = w.playerX, oy = w.playerY;
        // 玩家前方（南=+y）和右方（东=+x）各放一块石头，目标斜向 (x+1,y+1) 保持空气。
        w.setBlock(16, 13, 4, "stone");
        w.setBlock(17, 12, 4, "stone");
        // 朝东南方向持续输入（相对 yaw=-45: 屏幕显示右下方 = D 方向? 直接设置相机 yaw 方便控制）
        s.renderer.setView(-45, 0);
        // yaw=-45 的 forward=(-0.707,0.707)? 我们的视角 forward=(cos yaw,sin yaw) → (+0.707,-0.707)，注意与旧 orbit 不同。
        // 改用 +x/+y 世界方向：yaw=45°的 forward=(+x,+y)/√2。
        s.renderer.setView(45, 0);
        for (int i = 0; i < 120; i++) s.step(1 / 120.0, new GameSession.MoveInput(1, 0, false, false, false));
        // 若斜向穿墙角，玩家会到 (16.8,12.8) 附近之外；AABB 半宽 0.3，被前方+右侧石墙挡住后不能越过两格。
        assertTrue(w.playerX < 16.71, "playerX should be stopped by east wall, was " + w.playerX);
        assertTrue(w.playerY < 12.71, "playerY should be stopped by south wall, was " + w.playerY);
        assertFalse(w.playerX > 16.71 && w.playerY > 12.71);
        // 清理石块后同一输入可继续前进（证明不是输入无效）。
        w.setBlock(16, 13, 4, "air"); w.setBlock(17, 12, 4, "air");
        double bx = w.playerX, by = w.playerY;
        for (int i = 0; i < 80; i++) s.step(1 / 120.0, new GameSession.MoveInput(1, 0, false, false, false));
        assertTrue(w.playerX > bx + 0.2 || w.playerY > by + 0.2);
        assertTrue(ox != w.playerX || oy != w.playerY);
    }

    @Test void inventorySupportsHotbarBackpackStacksAndMoves() {
        Inventory inv = new Inventory(content);
        assertEquals(36, inv.totalSize());
        inv.setSlot(0, "stone", 90);
        inv.setSlot(9, "stone", 20);
        inv.setSlot(1, "machine_casing", 4);
        assertEquals(110, inv.count("stone"));
        inv.add("stone", 20);
        assertEquals(130, inv.count("stone"));
        assertEquals(99, inv.getSlot(0).count);
        assertEquals(31, inv.getSlot(9).count);
        inv.select(1);
        assertEquals("machine_casing", inv.selectedSlot().itemId);
        assertTrue(inv.consumeSelected(1));
        assertEquals(3, inv.count("machine_casing"));
        assertTrue(inv.moveStack(1, 9));
        assertEquals("stone", inv.getSlot(1).itemId);
        assertEquals("machine_casing", inv.getSlot(9).itemId);
        assertEquals(1, inv.findDestination("stone", 0, 9));
        assertEquals(2, inv.findDestination("coal", 0, 9));
        assertTrue(inv.remove("stone", 130));
        assertEquals(0, inv.count("stone"));
        assertFalse(inv.remove("stone", 1));
    }

    @Test void jumpClearsOneBlockAndFallsBackContinuously() {
        GameSession s = new GameSession(content);
        double groundZ = s.world.playerZ;
        double maxZ = groundZ;
        // 只在第一帧按下 jump，之后松开；固定 120Hz 连续步进。
        s.step(1 / 120.0, new GameSession.MoveInput(0, 0, true, false, false));
        for (int i = 0; i < 360; i++) {
            s.step(1 / 120.0, GameSession.MoveInput.NONE);
            maxZ = Math.max(maxZ, s.world.playerZ);
        }
        assertEquals(GameSession.JUMP_HEIGHT, maxZ - groundZ, 0.03, "jump apex should match the tuned 1-block-clearance jump");
        assertTrue(maxZ - groundZ > 1.0 && maxZ - groundZ < 1.4, "must clear 1 block but not 2 blocks");
        assertTrue(s.onGround, "player should land after jump");
        assertEquals(groundZ, s.world.playerZ, 1e-6);
    }

    @Test void unsupportedPlayerFallsContinuouslyToNextSolidFloor() {
        GameSession s = new GameSession(content);
        StoneWorld w = s.world;
        for (int z = 1; z <= 3; z++) w.setBlock(16, 12, z, "air");
        for (int i = 0; i < 300; i++) s.step(1 / 120.0, GameSession.MoveInput.NONE);
        assertEquals(1.0, w.playerZ, 0.01);
        assertTrue(s.onGround);
        // 已到达 z=1 的固体底面，不会继续穿过 z=0 石基。
        for (int i = 0; i < 60; i++) s.step(1 / 120.0, GameSession.MoveInput.NONE);
        assertEquals(1.0, w.playerZ, 0.01);
    }

    @Test void jumpingForwardCanClimbOntoOneBlockStep() {
        GameSession s = new GameSession(content);
        StoneWorld w = s.world;
        // 在玩家南侧（+y）紧邻位置放一格高台阶：z=4 的石头，顶面是 z=5。
        w.setBlock(16, 13, 4, "stone");
        s.renderer.setView(90, 0); // 面向 +y
        double maxZ = w.playerZ;
        boolean stoodOnStep = false;
        for (int i = 0; i < 120; i++) {
            // 40Hz 相当于桌面主计时器（25ms）的离散步长；必须在此步长也能稳定跳上，而不是只在高频测试里碰巧成功。
            s.step(1 / 40.0, new GameSession.MoveInput(1, 0, i == 0, false, false));
            maxZ = Math.max(maxZ, w.playerZ);
            if (s.onGround && w.playerZ > 4.9 && w.playerY > 12.7) { stoodOnStep = true; break; }
        }
        assertEquals(5.15, maxZ, 0.04, "jump apex should clear the top of the 1-block step");
        assertTrue(stoodOnStep, "player should land on the 1-block-high step while moving forward");
        assertTrue(w.playerY > 12.7, "player should have moved onto the step, y=" + w.playerY);
        assertEquals(5.0, w.playerZ, 0.02, "player should stand on the 1-block-high step");
        assertTrue(s.onGround);
    }

    @Test void perspectiveRendererHasFirstAndThirdPersonAndRayTarget() {
        GameSession s = new GameSession(content);
        PerspectiveRenderer r = s.renderer;
        BufferedImage img = new BufferedImage(900, 640, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        r.setView(90, -50); // 向南并低头，准星必命中脚前地形
        assertNotNull(r.updateTarget());
        r.render(g, 900, 640);
        assertEquals(PerspectiveRenderer.ViewMode.FIRST, r.viewMode());
        assertTrue(r.state().pitchDeg() < 0);
        r.cycleViewMode(); assertEquals(PerspectiveRenderer.ViewMode.THIRD_BACK, r.viewMode());
        r.render(g, 900, 640);
        r.cycleViewMode(); assertEquals(PerspectiveRenderer.ViewMode.THIRD_FRONT, r.viewMode());
        r.render(g, 900, 640);
        r.cycleViewMode(); assertEquals(PerspectiveRenderer.ViewMode.FIRST, r.viewMode());
        g.dispose();
        // 鼠标向右转→yaw增大；鼠标向上→pitch增大（Minecraft 视角）。
        double yaw0 = r.yaw(), pitch0 = r.pitchDeg();
        r.look(20, -10);
        assertTrue(r.yaw() > yaw0);
        assertTrue(r.pitchDeg() > pitch0);
        // 初始世界射线从眼睛往前：同种子下应该能命中附近地形（不是固定 7×7×7 的旧拾取）。
        r.setView(90, -50);
        PerspectiveRenderer.BlockHit hit = r.updateTarget();
        assertNotNull(hit);
        assertEquals("stone", s.world.getBlock(hit.x(), hit.y(), hit.z()));
    }

    @Test void isometric7x7InspectorSupportsCutawayAndDefaultReadOnlyEditing() {
        GameSession s = new GameSession(content);
        IsometricRenderer iso = new IsometricRenderer(content);
        iso.setVolume(s.world.localCube(3));
        BufferedImage img = new BufferedImage(IsometricRenderer.VIEW_W, IsometricRenderer.VIEW_H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        iso.render(g);
        int full = iso.state().faceCount();
        assertTrue(full > 0);
        iso.setCut(IsometricRenderer.CutAxis.X, 3);
        iso.render(g);
        int cut = iso.state().faceCount();
        assertTrue(cut < full, "cutaway should hide closer half of the 7³ volume");
        assertTrue(cut > 0);
        assertTrue(iso.lastFaces().stream().anyMatch(f -> f.lx() == 3 && f.normal()[0] == 1), "cut plane should expose +x interior faces");
        // 剖切只改显示集合，不改世界；编辑默认关闭（默认只读），显式切换后才可改。
        assertEquals(3204, s.world.countBlock("stone"));
        com.gmnh.desktop.ui.IsoInspectPanel panel = new com.gmnh.desktop.ui.IsoInspectPanel(s, () -> {});
        assertFalse(panel.isEditEnabled(), "7³ inspector must be read-only by default");
        // 检视编辑走 GameSession 的面操作（volume 局部→世界），默认仍只能显式调用才发生。
        iso.setCut(IsometricRenderer.CutAxis.NONE, 6);
        iso.render(g);
        IsometricRenderer.Face target = null;
        for (IsometricRenderer.Face f : iso.lastFaces()) {
            int tx = f.lx() + f.normal()[0], ty = f.ly() + f.normal()[1], tz = f.lz() + f.normal()[2];
            if (tx < 0 || ty < 0 || tz < 0 || tx >= 7 || ty >= 7 || tz >= 7) continue;
            String before = s.world.getBlock(iso.volume().originX() + tx, iso.volume().originY() + ty, iso.volume().originZ() + tz);
            if (!"air".equals(before)) continue;
            target = f; break;
        }
        assertNotNull(target);
        s.inventory.select(2); // glass ×4
        assertTrue(s.placeIsoFace(iso.volume(), target));
        int wx = iso.volume().originX() + target.lx() + target.normal()[0];
        int wy = iso.volume().originY() + target.ly() + target.normal()[1];
        int wz = iso.volume().originZ() + target.lz() + target.normal()[2];
        assertEquals("glass", s.world.getBlock(wx, wy, wz));
        g.dispose();
    }

    @Test void closeWallFacesAreNearClippedInsteadOfVanishing() {
        GameSession s = new GameSession(content);
        // 玩家眼前贴着一根高于眼睛的 3 格石柱并向下看：侧面的上角会落在近平面后。
        // 旧实现只要有一个角在相机后就把整张面丢弃（贴墙时整块消失）；现在应裁剪后仍绘制。
        s.world.setBlock(16, 13, 4, "stone");
        s.world.setBlock(16, 13, 5, "stone");
        s.world.setBlock(16, 13, 6, "stone");
        s.renderer.setView(90, -55);
        BufferedImage img = new BufferedImage(900, 640, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        s.renderer.render(g, 900, 640);
        g.dispose();
        assertTrue(s.renderer.nearClippedLastRender(), "near-plane crossing face should be clipped and drawn, not dropped");
        // 暴露面缓存：连续再渲染（世界未改）不应改变结果，编辑后失效重建。
        Graphics2D g2 = img.createGraphics();
        s.renderer.render(g2, 900, 640);
        g2.dispose();
        assertTrue(s.renderer.nearClippedLastRender());
        s.world.setBlock(16, 13, 6, "air");
        s.renderer.setView(90, -55);
        Graphics2D g3 = img.createGraphics();
        s.renderer.render(g3, 900, 640);
        g3.dispose();
        assertNotNull(s.renderer.updateTarget());
    }

    @Test void kilnStampAndHotbarGlassPlacementWork() {
        GameSession s = new GameSession(content);
        assertTrue(s.stampKiln());
        assertEquals(1, s.found.size());
        assertEquals("stone_kiln", s.found.get(0).definitionId());
        assertEquals(22, s.found.get(0).counts().getOrDefault("structure", 0));
        assertEquals(1, s.found.get(0).counts().getOrDefault("controller", 0));
        assertEquals(1, s.found.get(0).counts().getOrDefault("item_input", 0));
        assertEquals(1, s.found.get(0).counts().getOrDefault("item_output", 0));
        assertEquals(1, s.found.get(0).counts().getOrDefault("energy_input", 0));
        assertEquals(1, s.found.get(0).counts().getOrDefault("air", 0));

        GameSession s2 = new GameSession(content);
        s2.renderer.setView(90, -50);
        PerspectiveRenderer.BlockHit hit = s2.renderer.updateTarget();
        assertNotNull(hit);
        s2.inventory.select(2); // glass ×4
        assertEquals("glass", s2.inventory.selectedSlot().itemId);
        int tx = hit.x() + hit.nx(), ty = hit.y() + hit.ny(), tz = hit.z() + hit.nz();
        assertTrue(s2.placeTarget());
        assertEquals("glass", s2.world.getBlock(tx, ty, tz));
        assertEquals(3, s2.inventory.count("glass"));
        assertEquals(3, s2.inventory.selectedSlot().count);
        // 左键再把这块玻璃挖回来（若它是新放置的，准星应仍指向它的面）。
        assertTrue(s2.mineTarget());
        assertEquals(4, s2.inventory.count("glass"));
    }
}

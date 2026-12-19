package com.gmnh.desktop.render;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.content.ContentRegistry;
import com.gmnh.desktop.world.StoneWorld;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Minecraft 风格的第一/第三人称透视渲染器。
 * 不再渲染固定 7×7×7 局部立方体：当前世界所有在视距内的暴露面都会投影。
 * 世界网格保持整数方块；玩家位置/相机位置/碰撞由 GameSession 的 double 坐标负责。
 */
public final class PerspectiveRenderer {
    public enum ViewMode {
        FIRST("第一人称"), THIRD_BACK("第三人称·背后"), THIRD_FRONT("第三人称·正面");
        public final String label;
        ViewMode(String label) { this.label = label; }
    }
    public record BlockHit(int x, int y, int z, int nx, int ny, int nz) {}
    public record State(double yaw, double yawNormalized, double pitchDeg, ViewMode viewMode) {}
    private record Cam(double[] pos, double[] fwd, double[] right, double[] up, double focal, int w, int h) {}
    private record RenderFace(double[][] poly, double depth, Color color, boolean avatar) {}
    /** 世界缓存里的“仅暴露面”几何：世界坐标角点 + 面中心；只有世界修改后才重建。 */
    private record WorldFace(String type, int faceIndex, int[] normal, double[][] corners, double[] center) {}
    private static final double FOV_DEG = 70, VIEW_DISTANCE = 48, EYE_HEIGHT = 1.62, CAMERA_DISTANCE = 4.2;
    private static final int[][] NORMALS = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
    private static final double[][][] CORNERS = {
            {{1,0,0},{1,1,0},{1,1,1},{1,0,1}},
            {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},
            {{0,1,0},{0,1,1},{1,1,1},{1,1,0}},
            {{0,0,0},{1,0,0},{1,0,1},{0,0,1}},
            {{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
            {{0,0,0},{0,1,0},{1,1,0},{1,0,0}}
    };
    private final ContentRegistry content;
    private StoneWorld world;
    private double yaw = -45, pitchDeg = -20;
    private ViewMode viewMode = ViewMode.FIRST;
    private BlockHit target;
    private List<WorldFace> cachedExposedFaces = List.of();
    private StoneWorld cachedWorld;
    private int cachedRevision = -1;
    private boolean nearClippedLastRender;

    public PerspectiveRenderer(ContentRegistry content) { this.content = content; }
    public void setWorld(StoneWorld world) { this.world = world; this.cachedWorld = null; this.cachedExposedFaces = List.of(); this.cachedRevision = -1; }
    public double yaw() { return yaw; }
    public double pitchDeg() { return pitchDeg; }
    public ViewMode viewMode() { return viewMode; }
    public void setViewMode(ViewMode mode) { if (mode != null) viewMode = mode; }
    public BlockHit target() { return target; }
    public boolean nearClippedLastRender() { return nearClippedLastRender; }
    public void setTarget(BlockHit t) { target = t; }
    public State state() { return new State(yaw, ((yaw % 360) + 360) % 360, pitchDeg, viewMode); }
    public void setView(double yaw, double pitch) { this.yaw = yaw; this.pitchDeg = clamp(pitch, -89, 89); updateTarget(); }
    public void look(double dx, double dy) {
        yaw += dx * 0.16;
        pitchDeg = clamp(pitchDeg - dy * 0.16, -89, 89);
        updateTarget();
    }
    public void cycleViewMode() {
        viewMode = switch (viewMode) { case FIRST -> ViewMode.THIRD_BACK; case THIRD_BACK -> ViewMode.THIRD_FRONT; case THIRD_FRONT -> ViewMode.FIRST; };
    }
    public void resetView() { yaw = -45; pitchDeg = -20; viewMode = ViewMode.FIRST; updateTarget(); }
    private static double clamp(double v, double lo, double hi) { return Math.min(hi, Math.max(lo, v)); }
    private static double dot(double[] a, double[] b) { return a[0]*b[0] + a[1]*b[1] + a[2]*b[2]; }
    private static double[] norm(double[] a) {
        double l = Math.sqrt(a[0]*a[0] + a[1]*a[1] + a[2]*a[2]); if (l == 0) l = 1;
        return new double[]{a[0]/l, a[1]/l, a[2]/l};
    }
    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]};
    }
    public double[] viewDirection() {
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitchDeg);
        double cp = Math.cos(pr);
        return new double[]{cp * Math.cos(yr), cp * Math.sin(yr), Math.sin(pr)};
    }
    public double[] eye() { return new double[]{world.playerX, world.playerY, world.playerZ + EYE_HEIGHT}; }
    public double[] forwardHorizontal() {
        double yr = Math.toRadians(yaw); return new double[]{Math.cos(yr), Math.sin(yr)};
    }

    /** 从玩家眼睛沿视线方向做 voxel DDA 拾取（Minecraft 风格的准星目标）。 */
    private static BlockHit raycast(StoneWorld world, double[] origin, double[] direction, double reach) {
        return raycast(world, origin[0], origin[1], origin[2], direction[0], direction[1], direction[2], reach);
    }
    public BlockHit updateTarget() { target = world == null ? null : raycast(world, eye(), viewDirection(), 6.0); return target; }
    public static BlockHit raycast(StoneWorld world, double ox, double oy, double oz, double dx, double dy, double dz, double reach) {
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz);
        int sx = dx > 0 ? 1 : dx < 0 ? -1 : 0, sy = dy > 0 ? 1 : dy < 0 ? -1 : 0, sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double tdx = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dx);
        double tdy = dy == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dy);
        double tdz = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dz);
        double tx = dx > 0 ? (x + 1 - ox) / dx : dx < 0 ? (x - ox) / dx : Double.POSITIVE_INFINITY;
        double ty = dy > 0 ? (y + 1 - oy) / dy : dy < 0 ? (y - oy) / dy : Double.POSITIVE_INFINITY;
        double tz = dz > 0 ? (z + 1 - oz) / dz : dz < 0 ? (z - oz) / dz : Double.POSITIVE_INFINITY;
        int nx = 0, ny = 0, nz = 0; double t = 0;
        for (int i = 0; i < 256 && t <= reach; i++) {
            String id = world.getBlock(x, y, z);
            if (id != null && world.isSolid(id)) return new BlockHit(x, y, z, nx, ny, nz);
            if (tx <= ty && tx <= tz) { x += sx; t = tx; tx += tdx; nx = -sx; ny = 0; nz = 0; }
            else if (ty <= tz) { y += sy; t = ty; ty += tdy; nx = 0; ny = -sy; nz = 0; }
            else { z += sz; t = tz; tz += tdz; nx = 0; ny = 0; nz = -sz; }
        }
        return null;
    }
    public BlockHit raycast(double ox, double oy, double oz, double dx, double dy, double dz, double reach) {
        return raycast(world, ox, oy, oz, dx, dy, dz, reach);
    }

    private double[] findThirdPersonPosition(double[] eye, double[] dir, int sign) {
        for (double d = CAMERA_DISTANCE; d >= 0.25; d -= 0.12) {
            double cx = eye[0] + sign * dir[0] * d, cy = eye[1] + sign * dir[1] * d, cz = eye[2] + sign * dir[2] * d;
            String id = world.getBlock((int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz));
            if (id != null && !world.isSolid(id)) return new double[]{cx, cy, cz};
        }
        return new double[]{eye[0], eye[1], eye[2]};
    }
    private Cam makeCamera(int w, int h, ViewMode mode) {
        double[] eye = eye(), vd = viewDirection();
        double[] pos, dir;
        if (mode == ViewMode.FIRST) { pos = eye; dir = vd; }
        else if (mode == ViewMode.THIRD_BACK) { pos = findThirdPersonPosition(eye, vd, -1); dir = vd; }
        else { pos = findThirdPersonPosition(eye, vd, +1); dir = new double[]{-vd[0], -vd[1], -vd[2]}; }
        double[] right = norm(cross(new double[]{0, 0, 1}, dir));
        double[] up = norm(cross(dir, right));
        double focal = 0.5 * h / Math.tan(Math.toRadians(FOV_DEG) / 2);
        return new Cam(pos, dir, right, up, focal, w, h);
    }
    private double[] project(double[] p, Cam c) {
        double dx = p[0] - c.pos[0], dy = p[1] - c.pos[1], dz = p[2] - c.pos[2];
        double zc = dx*c.fwd[0] + dy*c.fwd[1] + dz*c.fwd[2];
        if (zc <= 0.05) return null;
        double xc = dx*c.right[0] + dy*c.right[1] + dz*c.right[2];
        double yc = dx*c.up[0] + dy*c.up[1] + dz*c.up[2];
        return new double[]{c.w / 2.0 + c.focal * xc / zc, c.h / 2.0 - c.focal * yc / zc, zc};
    }
    private static Color shade(int[] color, int faceIndex) {
        double factor = switch (faceIndex) {
            case 4 -> 1.0;
            case 5 -> 0.42;
            case 0 -> 0.82;
            case 1 -> 0.72;
            case 2 -> 0.76;
            default -> 0.65;
        };
        int r = Math.min(255, Math.max(0, (int) Math.round(color[0] * factor)));
        int gg = Math.min(255, Math.max(0, (int) Math.round(color[1] * factor)));
        int b = Math.min(255, Math.max(0, (int) Math.round(color[2] * factor)));
        return new Color(r, gg, b);
    }
    /** 只缓存“暴露面”：六邻格不是实心固体的面；世界不改就不重复扫描 32×24×8。 */
    private void ensureExposedFaceCache() {
        if (cachedWorld == world && cachedRevision == world.revision()) return;
        List<WorldFace> out = new ArrayList<>();
        for (int z = 0; z < world.height; z++) for (int y = 0; y < world.depth; y++) for (int x = 0; x < world.width; x++) {
            String id = world.getBlock(x, y, z);
            if (id == null || "air".equals(id)) continue;
            for (int fi = 0; fi < 6; fi++) {
                int[] n = NORMALS[fi];
                String neighbor = world.getBlock(x+n[0], y+n[1], z+n[2]);
                if (neighbor != null && !"air".equals(neighbor) && world.isSolid(neighbor)) continue;
                double[][] corners = new double[4][3];
                double[] center = {0, 0, 0};
                for (int i = 0; i < 4; i++) {
                    corners[i] = new double[]{x + CORNERS[fi][i][0], y + CORNERS[fi][i][1], z + CORNERS[fi][i][2]};
                    center[0] += corners[i][0] / 4.0; center[1] += corners[i][1] / 4.0; center[2] += corners[i][2] / 4.0;
                }
                out.add(new WorldFace(id, fi, n, corners, center));
            }
        }
        cachedExposedFaces = List.copyOf(out); cachedWorld = world; cachedRevision = world.revision();
    }
    private static double[] toCameraSpace(double[] p, Cam c) {
        double dx = p[0]-c.pos[0], dy = p[1]-c.pos[1], dz = p[2]-c.pos[2];
        return new double[]{dx*c.right[0]+dy*c.right[1]+dz*c.right[2],
                dx*c.up[0]+dy*c.up[1]+dz*c.up[2], dx*c.fwd[0]+dy*c.fwd[1]+dz*c.fwd[2]};
    }
    /**
     * 相机空间近裁剪 + 透视投影。以前只要有一个角在近平面后就丢掉整张面，
     * 玩家贴紧墙/低头看脚边时整块会“消失”；这里按近平面 z=0.05 用 Sutherland–Hodgman 裁剪多边形。
     */
    private double[][] clipFace(double[][] worldCorners, Cam cam) {
        int n = worldCorners.length;
        double[][] camPts = new double[n][3];
        double zmax = Double.NEGATIVE_INFINITY, minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        boolean anyBehind = false;
        for (int i = 0; i < n; i++) {
            camPts[i] = toCameraSpace(worldCorners[i], cam);
            double z = camPts[i][2];
            zmax = Math.max(zmax, z);
            minX = Math.min(minX, camPts[i][0]); maxX = Math.max(maxX, camPts[i][0]);
            minY = Math.min(minY, camPts[i][1]); maxY = Math.max(maxY, camPts[i][1]);
            if (z < 0.05) anyBehind = true;
        }
        if (zmax < 0.05) return null;
        double tanY = Math.tan(Math.toRadians(FOV_DEG) / 2), tanX = tanY * cam.w / Math.max(1, cam.h);
        // 保守的视锥拒绝：只对必然在视锥外的面提前剔除；视锥外的面不做投影。
        if (minX > zmax * tanX || maxX < -zmax * tanX || minY > zmax * tanY || maxY < -zmax * tanY) return null;
        if (anyBehind) nearClippedLastRender = true;
        java.util.ArrayList<double[]> out = new java.util.ArrayList<>(n + 1);
        double near = 0.05;
        for (int i = 0; i < n; i++) {
            double[] cur = camPts[i], prev = camPts[(i + n - 1) % n];
            boolean curIn = cur[2] >= near, prevIn = prev[2] >= near;
            if (curIn != prevIn) {
                double t = (near - prev[2]) / (cur[2] - prev[2]);
                out.add(new double[]{prev[0] + t*(cur[0]-prev[0]), prev[1] + t*(cur[1]-prev[1]), near});
            }
            if (curIn) out.add(cur);
        }
        if (out.size() < 3) return null;
        double[][] poly = new double[out.size()][2];
        for (int i = 0; i < out.size(); i++) {
            double[] p = out.get(i);
            poly[i] = new double[]{cam.w / 2.0 + cam.focal * p[0] / p[2], cam.h / 2.0 - cam.focal * p[1] / p[2]};
        }
        return poly;
    }
    private void addWorldFaces(List<RenderFace> faces, Cam cam) {
        ensureExposedFaceCache();
        double maxD2 = VIEW_DISTANCE * VIEW_DISTANCE;
        for (WorldFace wf : cachedExposedFaces) {
            double dcx = wf.center()[0] - cam.pos[0], dcy = wf.center()[1] - cam.pos[1], dcz = wf.center()[2] - cam.pos[2];
            double d2 = dcx*dcx + dcy*dcy + dcz*dcz;
            if (d2 > maxD2) continue;
            int[] n = wf.normal();
            // dc = faceCenter - camera；朝相机的面 dot(dc, normal) < 0。
            if (dcx*n[0] + dcy*n[1] + dcz*n[2] >= 0) continue; // 背面剔除
            double[][] poly = clipFace(wf.corners(), cam);
            if (poly == null) continue;
            ContentDefs.BlockDef def = content.getBlock(wf.type());
            if (def == null) continue;
            faces.add(new RenderFace(poly, d2, shade(new int[]{def.r(), def.g(), def.b()}, wf.faceIndex()), false));
        }
    }
    private void addBoxFaces(List<RenderFace> faces, Cam cam, double x0, double y0, double z0, double x1, double y1, double z1, int[] color) {
        double[][] corners = {
                {x1,y0,z0},{x1,y1,z0},{x1,y1,z1},{x1,y0,z1},
                {x0,y0,z0},{x0,y0,z1},{x0,y1,z1},{x0,y1,z0},
                {x0,y1,z0},{x0,y1,z1},{x1,y1,z1},{x1,y1,z0},
                {x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1},
                {x0,y0,z1},{x1,y0,z1},{x1,y1,z1},{x0,y1,z1},
                {x0,y0,z0},{x0,y1,z0},{x1,y1,z0},{x1,y0,z0}
        };
        double[] center = {(x0+x1)/2.0, (y0+y1)/2.0, (z0+z1)/2.0};
        for (int fi = 0; fi < 6; fi++) {
            int[] n = NORMALS[fi];
            double[] fc = {center[0]+n[0]*((x1-x0)/2.0), center[1]+n[1]*((y1-y0)/2.0), center[2]+n[2]*((z1-z0)/2.0)};
            double[] v = {cam.pos[0]-fc[0], cam.pos[1]-fc[1], cam.pos[2]-fc[2]};
            if (v[0]*n[0] + v[1]*n[1] + v[2]*n[2] <= 0) continue;
            double[][] quad = {corners[fi*4], corners[fi*4+1], corners[fi*4+2], corners[fi*4+3]};
            double[][] poly = clipFace(quad, cam);
            if (poly == null) continue;
            double dx = fc[0]-cam.pos[0], dy = fc[1]-cam.pos[1], dz = fc[2]-cam.pos[2];
            faces.add(new RenderFace(poly, dx*dx+dy*dy+dz*dz, shade(color, fi), true));
        }
    }
    private void addAvatar(List<RenderFace> faces, Cam cam) {
        double px = world.playerX, py = world.playerY, pz = world.playerZ;
        int[] pants = {49, 75, 136}, shirt = {62, 142, 150}, skin = {211, 171, 135}, hair = {49, 38, 31};
        addBoxFaces(faces, cam, px-.24, py-.13, pz, px-.02, py+.13, pz+.72, pants);
        addBoxFaces(faces, cam, px+.02, py-.13, pz, px+.24, py+.13, pz+.72, pants);
        addBoxFaces(faces, cam, px-.25, py-.14, pz+.72, px+.25, py+.14, pz+1.32, shirt);
        addBoxFaces(faces, cam, px-.25, py-.14, pz+1.32, px+.25, py+.14, pz+1.80, skin);
        addBoxFaces(faces, cam, px-.27, py-.145, pz+1.66, px+.27, py+.145, pz+1.82, hair);
        addBoxFaces(faces, cam, px-.43, py-.11, pz+.74, px-.25, py+.11, pz+1.29, shirt);
        addBoxFaces(faces, cam, px+.25, py-.11, pz+.74, px+.43, py+.11, pz+1.29, shirt);
    }
    private static void fillPoly(Graphics2D g, double[][] p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0][0], p[0][1]);
        for (int i = 1; i < p.length; i++) path.lineTo(p[i][0], p[i][1]);
        path.closePath(); g.fill(path);
    }
    private void drawTargetOutline(Graphics2D g, Cam cam) {
        if (target == null) return;
        double x = target.x(), y = target.y(), z = target.z(), e = .004;
        double[][] corners = {
                {x-e,y-e,z-e},{x+1+e,y-e,z-e},{x+1+e,y+1+e,z-e},{x-e,y+1+e,z-e},
                {x-e,y-e,z+1+e},{x+1+e,y-e,z+1+e},{x+1+e,y+1+e,z+1+e},{x-e,y+1+e,z+1+e}
        };
        int[][] edges = {{0,1},{1,2},{2,3},{3,0},{4,5},{5,6},{6,7},{7,4},{0,4},{1,5},{2,6},{3,7}};
        g.setColor(new Color(255,243,188,240)); g.setStroke(new BasicStroke(2.2f));
        double[][] pp = new double[8][];
        for (int i = 0; i < 8; i++) pp[i] = project(corners[i], cam);
        for (int[] e2 : edges) {
            if (pp[e2[0]] == null || pp[e2[1]] == null) continue;
            g.draw(new Line2D.Double(pp[e2[0]][0], pp[e2[0]][1], pp[e2[1]][0], pp[e2[1]][1]));
        }
    }
    /** 主视图：按用户选择的 F5 视角渲染。 */
    public void render(Graphics2D g, int w, int h) { renderWith(g, w, h, viewMode, true); }
    private void renderWith(Graphics2D g, int w, int h, ViewMode cameraMode, boolean hud) {
        if (world == null || w < 2 || h < 2) return;
        nearClippedLastRender = false;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, 0, new Color(12, 25, 36), 0, h, new Color(5, 13, 17)));
        g.fillRect(0, 0, w, h);
        Cam cam = makeCamera(w, h, cameraMode);
        List<RenderFace> faces = new ArrayList<>();
        addWorldFaces(faces, cam);
        if (cameraMode != ViewMode.FIRST) addAvatar(faces, cam);
        faces.sort(Comparator.comparingDouble(RenderFace::depth).reversed());
        g.setStroke(new BasicStroke(1.05f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (RenderFace f : faces) {
            g.setColor(f.color); fillPoly(g, f.poly());
            g.setColor(new Color(4, 12, 16, 205)); 
            Path2D.Double edge = new Path2D.Double(); edge.moveTo(f.poly()[0][0], f.poly()[0][1]);
            for (int i = 1; i < f.poly().length; i++) edge.lineTo(f.poly()[i][0], f.poly()[i][1]); edge.closePath(); g.draw(edge);
        }
        drawTargetOutline(g, cam);
        if (hud) {
            g.setColor(new Color(240, 238, 220, 230)); g.setStroke(new BasicStroke(1.5f));
            g.draw(new Line2D.Double(w/2.0 - 6, h/2.0, w/2.0 + 6, h/2.0));
            g.draw(new Line2D.Double(w/2.0, h/2.0 - 6, w/2.0, h/2.0 + 6));
            g.setFont(com.gmnh.desktop.ui.UiKit.mono(java.awt.Font.BOLD, 11f));
            g.setColor(new Color(255, 242, 178, 210));
            g.drawString(cameraMode.label + " · F5 切换", 10, 18);
            g.setColor(new Color(160, 190, 186, 220));
            g.drawString("视距 " + (int) VIEW_DISTANCE + " · 世界 " + world.width + "×" + world.depth + "×" + world.height, 10, 34);
        }
    }
}

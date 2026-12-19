package com.gmnh.desktop.render;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.content.ContentRegistry;
import com.gmnh.desktop.world.StoneWorld;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Java2D 版真等距像素渲染器：与网页纵切 v8 同几何（默认俯角 asin(1/√3)）和拾取。 */
public final class IsometricRenderer {
    public enum CutAxis { NONE, X, Y, Z }
    public static final int VIEW_W = 720, VIEW_H = 620;
    public static final double S = 36, T = S / Math.sqrt(3), H = 2 * S / Math.sqrt(3);
    public static final double OX = 360, OY = 312, SCALE = S * Math.sqrt(2);
    public static final double ELEVATION = Math.asin(1 / Math.sqrt(3));
    public static final double DEFAULT_PITCH = Math.toDegrees(ELEVATION);
    public static final double MIN_PITCH = 10, MAX_PITCH = 80;
    public static final double DEFAULT_YAW = -45;

    public record Face(int id, String type, int[] normal, int lx, int ly, int lz, double[][] poly, double depth) {
        public int nx() { return normal[0]; }
        public int ny() { return normal[1]; }
        public int nz() { return normal[2]; }
    }
    public record Basis(int[] forward, int[] back, int[] right, int[] left) {}
    public record State(double yaw, double yawNormalized, double pitchDeg, boolean autoRotate, int size, int faceCount) {}
    private record Cam(double[] toCamera, double[] forward, double[] right, double[] up) {}
    private record FaceSpec(int axis, int sign, int[] normal, double[][] corners) {}
    private static final int[][] UNIT8 = {{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1}};
    private static final List<FaceSpec> FACE_SPECS = buildSpecs();

    private final ContentRegistry content;
    private StoneWorld.Volume volume = new StoneWorld.Volume(7, new String[343], 0, 0, 0);
    private double yaw = DEFAULT_YAW, pitchDeg = DEFAULT_PITCH;
    private boolean autoRotate;
    private Integer hoverId;
    private List<Face> lastFaces = List.of();
    private int frames;
    private CutAxis cutAxis = CutAxis.NONE;
    private int cutLayer = 6;

    public IsometricRenderer(ContentRegistry content) {
        this.content = content;
        java.util.Arrays.fill(volume.blocks(), "air");
    }

    private static List<FaceSpec> buildSpecs() {
        // 角点顺序与网页一致：从面外看逆时针（poly[0]→[1] 为顶边高亮边）。
        List<FaceSpec> out = new ArrayList<>();
        out.add(new FaceSpec(0, +1, new int[]{1,0,0}, new double[][]{{1,0,0},{1,1,0},{1,1,1},{1,0,1}}));
        out.add(new FaceSpec(0, -1, new int[]{-1,0,0}, new double[][]{{0,0,0},{0,0,1},{0,1,1},{0,1,0}}));
        out.add(new FaceSpec(1, +1, new int[]{0,1,0}, new double[][]{{0,1,0},{0,1,1},{1,1,1},{1,1,0}}));
        out.add(new FaceSpec(1, -1, new int[]{0,-1,0}, new double[][]{{0,0,0},{1,0,0},{1,0,1},{0,0,1}}));
        out.add(new FaceSpec(2, +1, new int[]{0,0,1}, new double[][]{{0,0,1},{1,0,1},{1,1,1},{0,1,1}}));
        out.add(new FaceSpec(2, -1, new int[]{0,0,-1}, new double[][]{{0,0,0},{0,1,0},{1,1,0},{1,0,0}}));
        return out;
    }

    public void setVolume(StoneWorld.Volume v) {
        this.volume = v;
        this.hoverId = null;
    }
    public StoneWorld.Volume volume() { return volume; }
    public void setHoverId(Integer id) { this.hoverId = id; }
    public Integer hoverId() { return hoverId; }
    public List<Face> lastFaces() { return lastFaces; }
    public int frames() { return frames; }
    public CutAxis cutAxis() { return cutAxis; }
    public int cutLayer() { return cutLayer; }
    /** 剖切：只显示对应轴坐标 <= layer 的方块（结构露出内部切面）。NONE=不剖切。 */
    public void setCut(CutAxis axis, int layer) {
        this.cutAxis = axis == null ? CutAxis.NONE : axis;
        this.cutLayer = Math.max(0, Math.min(volume.size() - 1, layer));
        this.hoverId = null;
    }
    public void setYaw(double yaw) { this.yaw = yaw; }
    public void stepYaw(double delta) { this.yaw += delta; }
    public void setPitch(double pitch) { this.pitchDeg = clamp(pitch, MIN_PITCH, MAX_PITCH); }
    public void stepPitch(double delta) { this.pitchDeg = clamp(this.pitchDeg + delta, MIN_PITCH, MAX_PITCH); }
    public void setView(double yaw, double pitch) { this.yaw = yaw; this.pitchDeg = clamp(pitch, MIN_PITCH, MAX_PITCH); }
    public void look(double dx, double dy) {
        this.yaw -= dx * 0.28;
        this.pitchDeg = clamp(this.pitchDeg + dy * 0.18, MIN_PITCH, MAX_PITCH);
    }
    public void reset() { this.yaw = DEFAULT_YAW; this.pitchDeg = DEFAULT_PITCH; this.autoRotate = false; this.hoverId = null; }
    public boolean autoRotate() { return autoRotate; }
    public void setAuto(boolean value) { this.autoRotate = value; }
    public double yaw() { return yaw; }
    public double pitchDeg() { return pitchDeg; }
    public State state() {
        return new State(yaw, ((yaw % 360) + 360) % 360, pitchDeg, autoRotate, volume.size(), lastFaces.size());
    }

    private String at(int x, int y, int z) { return volume.get(x, y, z); }
    private boolean shown(int x, int y, int z) {
        if ("air".equals(at(x, y, z))) return false;
        return switch (cutAxis) {
            case NONE -> true;
            case X -> x <= cutLayer;
            case Y -> y <= cutLayer;
            case Z -> z <= cutLayer;
        };
    }
    private static double dot3(double[] a, double[] b) { return a[0]*b[0] + a[1]*b[1] + a[2]*b[2]; }
    private static double[] norm3(double[] a) {
        double l = Math.sqrt(a[0]*a[0] + a[1]*a[1] + a[2]*a[2]);
        if (l == 0) l = 1;
        return new double[]{a[0]/l, a[1]/l, a[2]/l};
    }
    private static double[] cross3(double[] a, double[] b) {
        return new double[]{a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]};
    }
    private static double clamp(double v, double lo, double hi) { return Math.min(hi, Math.max(lo, v)); }
    private Cam cameraParts(double yawDeg, double pitchDeg) {
        double yawR = Math.toRadians(yawDeg), pitchR = Math.toRadians(pitchDeg);
        double ce = Math.cos(pitchR), se = Math.sin(pitchR);
        double[] toCam = {ce * Math.cos(yawR), ce * Math.sin(yawR), se};
        double[] forward = {-toCam[0], -toCam[1], -toCam[2]};
        double[] right = norm3(cross3(forward, new double[]{0, 0, 1}));
        double[] up = norm3(cross3(right, forward));
        return new Cam(toCam, forward, right, up);
    }
    private double[] project(double[] p, Cam cam) {
        double c = volume.size() / 2.0;
        double dx = p[0]-c, dy = p[1]-c, dz = p[2]-c;
        return new double[]{OX + (dx*cam.right[0]+dy*cam.right[1]+dz*cam.right[2])*SCALE,
                OY - (dx*cam.up[0]+dy*cam.up[1]+dz*cam.up[2])*SCALE};
    }
    private static double[] corner(FaceSpec spec, int x, int y, int z, int i) {
        double[] c = spec.corners[i];
        return new double[]{x + c[0], y + c[1], z + c[2]};
    }
    private static double hash4(int a, int b, int c, int d) {
        int h = (a+11)*374761393 ^ (b+17)*668265263 ^ (c+23)*2147483647 ^ (d+29)*1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return Integer.toUnsignedLong(h ^ (h >>> 16)) / 4294967296.0;
    }
    private static double[] onFace(double[][] poly, double s, double t) {
        double tx = poly[0][0] + (poly[1][0]-poly[0][0])*s, ty = poly[0][1] + (poly[1][1]-poly[0][1])*s;
        double bx = poly[3][0] + (poly[2][0]-poly[3][0])*s, by = poly[3][1] + (poly[2][1]-poly[3][1])*s;
        return new double[]{tx + (bx-tx)*t, ty + (by-ty)*t};
    }
    private static Color faceColor(ContentDefs.BlockDef def, Face f, Cam cam) {
        double factor;
        if (f.normal()[2] > 0) factor = 1.06;
        else if (f.normal()[2] < 0) factor = 0.48;
        else factor = 0.73 + 0.14 * (f.normal()[0]*cam.right[0] + f.normal()[1]*cam.right[1]);
        return new Color((int)Math.round(clamp(def.r()*factor, 0, 255)), (int)Math.round(clamp(def.g()*factor, 0, 255)), (int)Math.round(clamp(def.b()*factor, 0, 255)));
    }
    private static void trace(Graphics2D g, double[][] poly) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(poly[0][0], poly[0][1]);
        for (int i = 1; i < poly.length; i++) p.lineTo(poly[i][0], poly[i][1]);
        p.closePath();
        g.draw(p);
    }
    private static void fill(Graphics2D g, double[][] poly) {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(poly[0][0], poly[0][1]);
        for (int i = 1; i < poly.length; i++) p.lineTo(poly[i][0], poly[i][1]);
        p.closePath();
        g.fill(p);
    }
    private void drawDetail(Graphics2D g, Face f, ContentDefs.BlockDef def) {
        var oldClip = g.getClip();
        Path2D.Double clip = new Path2D.Double();
        clip.moveTo(f.poly()[0][0], f.poly()[0][1]);
        for (int i = 1; i < 4; i++) clip.lineTo(f.poly()[i][0], f.poly()[i][1]);
        clip.closePath(); g.clip(clip);
        int seed = f.id()*31 + 7;
        if ("water".equals(f.type()) || "lava".equals(f.type())) {
            g.setColor("water".equals(f.type()) ? new Color(210,246,255,140) : new Color(255,238,170,158));
            g.setStroke(new BasicStroke(2f));
            for (int i = 0; i < 3; i++) {
                double t = .24 + i*.24 + hash4(seed, i, 2, 0)*.04;
                double[] a = onFace(f.poly(), .1 + hash4(seed, i, 3, 0)*.15, t);
                double[] b = onFace(f.poly(), .62 + hash4(seed, i, 4, 0)*.22, t);
                g.draw(new java.awt.geom.Line2D.Double(a[0], a[1], b[0], b[1]));
            }
        } else if ("oak_log".equals(f.type())) {
            g.setColor(new Color(60,36,20,140)); g.setStroke(new BasicStroke(2f));
            for (double s : new double[]{.32, .68}) {
                double[] a = onFace(f.poly(), s, .08), b = onFace(f.poly(), s, .94);
                g.draw(new java.awt.geom.Line2D.Double(a[0], a[1], b[0], b[1]));
            }
        } else if ("stone_kiln_controller".equals(f.type()) || "hatch".equals(def.category()) || "machine_casing".equals(f.type())) {
            double[][] panel = {onFace(f.poly(), .2,.2), onFace(f.poly(), .8,.2), onFace(f.poly(), .8,.8), onFace(f.poly(), .2,.8)};
            g.setColor(new Color(40,47,45,220)); fill(g, panel);
            double[] led = onFace(f.poly(), .5,.5);
            g.setColor("stone_kiln_controller".equals(f.type()) ? new Color(255,238,156,245) : new Color(133,234,217,230));
            g.fillRect((int)Math.round(led[0])-2, (int)Math.round(led[1])-2, 4, 4);
        } else {
            for (int i = 0; i < 3; i++) {
                double s = .14 + hash4(seed, i, 1, 0)*.72, t = .14 + hash4(seed, i, 2, 0)*.72;
                double[] p = onFace(f.poly(), s, t);
                g.setColor(i % 2 == 0 ? new Color(0,0,0,51) : new Color(255,255,255,41));
                g.fillRect((int)Math.round(p[0])-1, (int)Math.round(p[1])-1, 3, 2);
            }
        }
        g.setClip(oldClip);
    }

    public void render(Graphics2D g) {
        Cam cam = cameraParts(yaw, pitchDeg);
        int size = volume.size();
        g.setColor(new Color(6,16,20)); g.fillRect(0, 0, VIEW_W, VIEW_H);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0,0,0,72));
        g.fill(new Ellipse2D.Double(OX-180, OY + size*T + 6 - 44, 360, 88));
        List<Face> faces = new ArrayList<>();
        for (int z = 0; z < size; z++) for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            String id = at(x,y,z);
            if (!shown(x,y,z)) continue;
            int cellId = (z*size+y)*size+x;
            for (int si = 0; si < FACE_SPECS.size(); si++) {
                FaceSpec spec = FACE_SPECS.get(si);
                int[] n = spec.normal;
                if (n[0]*cam.toCamera[0] + n[1]*cam.toCamera[1] + n[2]*cam.toCamera[2] <= 1e-6) continue;
                if (shown(x+n[0], y+n[1], z+n[2])) continue;
                double[][] poly = new double[4][2];
                double[] center = new double[3];
                for (int i = 0; i < 4; i++) {
                    double[] p = corner(spec, x,y,z,i);
                    poly[i] = project(p, cam);
                    center[0] += p[0]/4; center[1] += p[1]/4; center[2] += p[2]/4;
                }
                faces.add(new Face(cellId*10+si, id, n, x,y,z, poly, dot3(center, cam.toCamera)));
            }
        }
        faces.sort(Comparator.comparingDouble(Face::depth));
        this.lastFaces = List.copyOf(faces);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (Face f : faces) {
            ContentDefs.BlockDef def = content.getBlock(f.type());
            if (def == null) def = new ContentDefs.BlockDef(f.type(), f.type(), "", List.of(), true, false, "?", new int[]{180,180,180}, "");
            g.setColor(faceColor(def, f, cam)); fill(g, f.poly());
            drawDetail(g, f, def);
            g.setColor(new Color(3,12,16,245)); trace(g, f.poly());
            if (f.normal()[2] > 0) {
                g.setColor(new Color(255,250,222,97)); g.setStroke(new BasicStroke(1.5f));
                g.draw(new java.awt.geom.Line2D.Double(f.poly()[0][0], f.poly()[0][1], f.poly()[1][0], f.poly()[1][1]));
                g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            }
        }
        if (hoverId != null) {
            for (Face f : faces) if (f.id() == hoverId) { g.setColor(new Color(255,242,178)); g.setStroke(new BasicStroke(3f)); trace(g, f.poly()); break; }
        }
        // 玩家中心金色菱形（和网页纵切一致）。
        Path2D.Double diamond = new Path2D.Double();
        diamond.moveTo(OX, OY-17); diamond.lineTo(OX+15, OY); diamond.lineTo(OX, OY+17); diamond.lineTo(OX-15, OY); diamond.closePath();
        g.setColor(new Color(241,197,106,242)); g.fill(diamond);
        g.setColor(new Color(10,19,19)); g.setStroke(new BasicStroke(3f)); g.draw(diamond);
        g.setColor(new Color(21,32,21)); g.fill(new Ellipse2D.Double(OX-4, OY-4, 8, 8));
        frames++;
    }

    public Face hitAtPoint(double x, double y) {
        for (int i = lastFaces.size()-1; i >= 0; i--) {
            Face f = lastFaces.get(i);
            boolean inside = false;
            for (int a = 0, b = f.poly().length-1; a < f.poly().length; b = a++) {
                double xi = f.poly()[a][0], yi = f.poly()[a][1], xj = f.poly()[b][0], yj = f.poly()[b][1];
                if (((yi > y) != (yj > y)) && (x < (xj-xi)*(y-yi)/(yj-yi)+xi)) inside = !inside;
            }
            if (inside) return f;
        }
        return null;
    }
    private static int[] snap8(double x, double y) {
        int[] best = UNIT8[0]; double bestDot = Double.NEGATIVE_INFINITY;
        for (int[] d : UNIT8) {
            double q = (d[0]*x + d[1]*y) / Math.hypot(d[0], d[1]);
            if (q > bestDot) { bestDot = q; best = d; }
        }
        return new int[]{best[0], best[1]};
    }
    public Basis getMovementBasis() {
        Cam cam = cameraParts(yaw, pitchDeg);
        int[] f = snap8(cam.up[0], cam.up[1]);
        int[] r = snap8(cam.right[0], cam.right[1]);
        return new Basis(f, new int[]{-f[0],-f[1]}, r, new int[]{-r[0],-r[1]});
    }
}

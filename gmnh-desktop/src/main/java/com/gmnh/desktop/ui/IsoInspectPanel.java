package com.gmnh.desktop.ui;

import com.gmnh.desktop.game.GameSession;
import com.gmnh.desktop.render.IsometricRenderer;
import com.gmnh.desktop.world.StoneWorld;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.util.Arrays;

/**
 * 右侧栏 ASCII 地图下方的 7×7×7 局部等距检视（旧“摄像机视角”本体）：
 * - 拖动旋转；轴/层剖切可揭露机器内部切面；默认只读。
 * - 只有点击“编辑：关（只读）”切到“编辑：开”之后，左键挖/右键放才会修改世界。
 * - 编辑时仍可拖动旋转（拖动超过阈值不算点击）。
 */
public final class IsoInspectPanel extends JPanel {
    private final GameSession session;
    private final IsometricRenderer iso;
    private final Runnable onChange;
    private final JPanel canvas = new JPanel() {
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            paintIso((Graphics2D) g);
        }
    };
    private final JButton cutCycleBtn = UiKit.smallButton("剖切：关");
    private final JButton cutMinusBtn = UiKit.smallButton("层−");
    private final JButton cutPlusBtn = UiKit.smallButton("层+");
    private final JButton resetViewBtn = UiKit.smallButton("回正");
    private final JButton editBtn = UiKit.smallButton("编辑：关（只读）");
    private final JLabel cutLabel = UiKit.mono("全部 7³ 方块", 10f, UiKit.MUTED);
    private boolean editEnabled = false;
    private boolean mouseDown = false, dragged = false;
    private int pressX, pressY, lastX, lastY;
    private double scale = 1, offsetX = 0, offsetY = 0;

    public IsoInspectPanel(GameSession session, Runnable onChange) {
        this.session = session; this.onChange = onChange;
        this.iso = new IsometricRenderer(session.content);
        this.iso.setVolume(session.world.localCube(3));
        this.iso.reset();
        setLayout(new BorderLayout(0, 4)); setOpaque(false);
        canvas.setPreferredSize(new Dimension(300, 192)); canvas.setOpaque(true); canvas.setBackground(UiKit.BG);
        canvas.setBorder(javax.swing.BorderFactory.createLineBorder(new Color(33, 61, 64)));
        add(canvas, BorderLayout.CENTER);
        JPanel ctrl = new JPanel(new BorderLayout()); ctrl.setOpaque(false);
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2)); row1.setOpaque(false);
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1)); row2.setOpaque(false);
        for (JButton b : new JButton[]{cutCycleBtn, cutMinusBtn, cutPlusBtn, resetViewBtn}) { b.setFont(UiKit.mono(Font.BOLD, 10f)); row1.add(b); }
        row2.add(cutLabel); row2.add(editBtn);
        ctrl.add(row1, BorderLayout.NORTH); ctrl.add(row2, BorderLayout.SOUTH);
        add(ctrl, BorderLayout.SOUTH);
        cutCycleBtn.addActionListener(e -> cycleCut());
        cutMinusBtn.addActionListener(e -> changeCutLayer(-1));
        cutPlusBtn.addActionListener(e -> changeCutLayer(1));
        resetViewBtn.addActionListener(e -> { iso.reset(); updateCutUi(); canvas.repaint(); session.say("局部 7³ 检视视角已回正：yaw " + iso.yaw() + "°，俯角 " + String.format(java.util.Locale.ROOT, "%.1f", iso.pitchDeg()) + "°。"); onChange.run(); });
        editBtn.addActionListener(e -> toggleEdit());
        canvas.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { mouseDown = true; dragged = false; pressX = lastX = e.getX(); pressY = lastY = e.getY(); }
            @Override public void mouseReleased(MouseEvent e) { mouseDown = false; onCanvasReleased(e); }
            @Override public void mouseExited(MouseEvent e) { if (!mouseDown) { iso.setHoverId(null); canvas.repaint(); } }
        });
        canvas.addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseDragged(MouseEvent e) { onCanvasDragged(e); }
            @Override public void mouseMoved(MouseEvent e) { if (!mouseDown) { double[] p = toLogical(e.getX(), e.getY()); setHover(iso.hitAtPoint(p[0], p[1])); } }
        });
        canvas.addMouseWheelListener(new MouseWheelListener() {
            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                if (iso.cutAxis() == IsometricRenderer.CutAxis.NONE) return;
                changeCutLayer(e.getWheelRotation() < 0 ? 1 : -1);
            }
        });
        updateCutUi();
    }

    public IsometricRenderer renderer() { return iso; }
    public boolean isEditEnabled() { return editEnabled; }
    /** 自动截图/测试入口：直接设置剖切轴、层与编辑开关（仍不会绕过默认只读逻辑）。 */
    public void setInspectionState(IsometricRenderer.CutAxis axis, int layer, boolean edit) {
        iso.setCut(axis == null ? IsometricRenderer.CutAxis.NONE : axis, Math.max(0, Math.min(6, layer)));
        updateCutUi();
        if (edit != editEnabled) {
            editEnabled = edit;
            editBtn.setText(editEnabled ? "编辑：开（可改动世界）" : "编辑：关（只读）");
            editBtn.setForeground(editEnabled ? UiKit.ACCENT : UiKit.TEXT);
        }
        canvas.repaint();
    }

    private void paintIso(Graphics2D g2) {
        int w = canvas.getWidth(), h = canvas.getHeight();
        g2.setColor(UiKit.BG); g2.fillRect(0, 0, w, h);
        scale = Math.min(w / (double) IsometricRenderer.VIEW_W, h / (double) IsometricRenderer.VIEW_H);
        offsetX = (w - IsometricRenderer.VIEW_W * scale) / 2.0;
        offsetY = (h - IsometricRenderer.VIEW_H * scale) / 2.0;
        Graphics2D g = (Graphics2D) g2.create();
        g.translate(offsetX, offsetY); g.scale(scale, scale);
        iso.render(g);
        g.dispose();
        g2.setFont(UiKit.mono(Font.BOLD, 11f));
        g2.setColor(editEnabled ? UiKit.ACCENT : new Color(160, 190, 186, 220));
        g2.drawString("7³ 局部检视 · " + (editEnabled ? "可编辑" : "只读"), 8, 16);
        g2.setColor(new Color(160, 190, 186, 210));
        g2.drawString(iso.cutAxis() == IsometricRenderer.CutAxis.NONE ? "拖动旋转" : cutDescription() + " · 滚轮调层", 8, 32);
    }
    private double[] toLogical(int px, int py) {
        return new double[]{(px - offsetX) / Math.max(.0001, scale), (py - offsetY) / Math.max(.0001, scale)};
    }
    private void setHover(IsometricRenderer.Face f) {
        Integer id = f == null ? null : f.id();
        if (!java.util.Objects.equals(id, iso.hoverId())) { iso.setHoverId(id); canvas.repaint(); }
    }
    private void onCanvasDragged(MouseEvent e) {
        int dx = e.getX() - lastX, dy = e.getY() - lastY; lastX = e.getX(); lastY = e.getY();
        if (Math.abs(e.getX() - pressX) + Math.abs(e.getY() - pressY) > 4) dragged = true;
        if (!dragged) return;
        // 拖动旋转：向右=逆时针 yaw 减小；向上=抬高等距俯角（与旧 7³ 预览一致的手感）。
        iso.setView(iso.yaw() - dx * 0.45, iso.pitchDeg() - dy * 0.25);
        iso.setHoverId(null);
        canvas.repaint();
    }
    private void onCanvasReleased(MouseEvent e) {
        if (dragged) { dragged = false; return; }
        double[] p = toLogical(e.getX(), e.getY());
        IsometricRenderer.Face f = iso.hitAtPoint(p[0], p[1]);
        setHover(f);
        if (f == null) { session.say("局部 7³ 检视：光标下没有方块面。"); onChange.run(); return; }
        if (!editEnabled) {
            session.say("局部 7³ 检视默认只读：可旋转/剖切查看机器内部；要与该视角交互，请先点击“编辑：关（只读）”切换为可编辑。");
            onChange.run(); return;
        }
        boolean changed = SwingUtilities.isRightMouseButton(e) ? session.placeIsoFace(iso.volume(), f) : session.mineIsoFace(iso.volume(), f);
        if (changed) { iso.setVolume(session.world.localCube(3)); iso.setHoverId(null); }
        onChange.run(); canvas.repaint();
    }
    private void toggleEdit() {
        editEnabled = !editEnabled;
        editBtn.setText(editEnabled ? "编辑：开（可改动世界）" : "编辑：关（只读）");
        editBtn.setForeground(editEnabled ? UiKit.ACCENT : UiKit.TEXT);
        session.say(editEnabled ? "局部 7³ 检视编辑已启用：拖动旋转；左键挖 / 右键在面外侧放当前手持方块。"
                : "局部 7³ 检视已恢复只读：可旋转、剖切查看，但点击不会修改世界。");
        onChange.run(); canvas.repaint();
    }
    private void cycleCut() {
        IsometricRenderer.CutAxis cur = iso.cutAxis();
        IsometricRenderer.CutAxis next = switch (cur) {
            case NONE -> IsometricRenderer.CutAxis.X;
            case X -> IsometricRenderer.CutAxis.Y;
            case Y -> IsometricRenderer.CutAxis.Z;
            case Z -> IsometricRenderer.CutAxis.NONE;
        };
        if (next == IsometricRenderer.CutAxis.NONE) iso.setCut(next, iso.cutLayer());
        else if (cur == IsometricRenderer.CutAxis.NONE) iso.setCut(next, 3); // 开启即切到中间，立刻能看到内部切面
        else iso.setCut(next, iso.cutLayer());
        updateCutUi();
        session.say("局部 7³ 剖切：" + cutDescription() + "。剖切只改变显示，不改世界。");
        onChange.run(); canvas.repaint();
    }
    private void changeCutLayer(int delta) {
        if (iso.cutAxis() == IsometricRenderer.CutAxis.NONE) { session.say("先点“剖切：关”循环切换到 X/Y/Z 轴，再用“层−/层+”（或滚轮）调剖切层。"); onChange.run(); return; }
        int next = Math.max(0, Math.min(6, iso.cutLayer() + delta));
        if (next == iso.cutLayer()) return;
        iso.setCut(iso.cutAxis(), next); updateCutUi();
        session.say("局部 7³ 剖切：" + cutDescription() + "（层坐标只保留≤层的方块；层 6 相当于该轴不切）。");
        onChange.run(); canvas.repaint();
    }
    private void updateCutUi() {
        IsometricRenderer.CutAxis a = iso.cutAxis();
        cutCycleBtn.setText("剖切：" + switch (a) { case NONE -> "关"; case X -> "X"; case Y -> "Y"; case Z -> "Z"; });
        cutMinusBtn.setEnabled(a != IsometricRenderer.CutAxis.NONE);
        cutPlusBtn.setEnabled(a != IsometricRenderer.CutAxis.NONE);
        cutLabel.setText(cutDescription());
    }
    private String cutDescription() {
        IsometricRenderer.CutAxis a = iso.cutAxis();
        if (a == IsometricRenderer.CutAxis.NONE) return "全部 7³ 方块";
        String axis = switch (a) { case X -> "x"; case Y -> "y"; case Z -> "z"; default -> ""; };
        int layer = iso.cutLayer();
        return layer >= 6 ? "显示 " + axis + "≤6（整轴可见）" : "显示 " + axis + "≤" + layer + "（其余隐藏）";
    }
    /** 主视图挖放/玩家移动后同步局部 7³ 数据；只有本地数据真的变了才清 hover。 */
    public void syncFromWorld() {
        StoneWorld.Volume v = session.world.localCube(3);
        if (v.originX() != iso.volume().originX() || v.originY() != iso.volume().originY() || v.originZ() != iso.volume().originZ()
                || !Arrays.equals(v.blocks(), iso.volume().blocks())) {
            iso.setVolume(v); canvas.repaint();
        }
    }
    public void repaintIso() { canvas.repaint(); }
}

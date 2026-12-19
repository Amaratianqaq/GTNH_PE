package com.gmnh.desktop.ui;

import com.gmnh.desktop.game.GameSession;
import com.gmnh.desktop.render.PerspectiveRenderer;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Minecraft 风格主视图：
 * - 点击视图捕获鼠标（AWT Robot 居中/隐藏光标，无边界），鼠标移动转视角；
 * - 准星射线决定目标，左键挖/右键放；Esc/F 释放鼠标；
 * - 未锁定时点击视图重新捕获；滚轮切换物品栏。
 */
public final class PreviewPanel extends JPanel {
    private final GameSession session;
    private final PerspectiveRenderer renderer;
    private final Consumer<String> targetListener;
    private final Runnable changeListener;
    private boolean lookMode = false;
    private Robot robot;
    private Cursor blankCursor;

    public PreviewPanel(GameSession session, Consumer<String> targetListener, Runnable changeListener) {
        this.session = session;
        this.renderer = session.renderer;
        this.targetListener = targetListener;
        this.changeListener = changeListener;
        setOpaque(true); setBackground(UiKit.BG); setFocusable(true);
        setPreferredSize(new Dimension(1000, 650));
        setBorder(javax.swing.BorderFactory.createLineBorder(new Color(33, 61, 64)));
        try {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            blankCursor = Toolkit.getDefaultToolkit().createCustomCursor(img, new Point(0, 0), "gmnh-blank");
        } catch (Exception ignored) { blankCursor = Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR); }
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override public void mouseMoved(MouseEvent e) { if (lookMode) onLookMoved(e); }
            @Override public void mouseDragged(MouseEvent e) { if (lookMode) onLookMoved(e); }
        });
        addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { onMousePressed(e); }
        });
        addMouseWheelListener(new MouseWheelListener() {
            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                if (!lookMode) return;
                int n = session.inventory.selected() + (e.getWheelRotation() > 0 ? 1 : -1);
                if (session.inventory.select(n)) {
                    session.say("滚轮：手持物品栏第 " + (session.inventory.selected() + 1) + " 格。");
                    changeListener.run(); repaint();
                }
            }
        });
    }

    public boolean isLookMode() { return lookMode; }
    public void requestPreviewFocus() { requestFocusInWindow(); }
    public void toggleLookMode() { if (lookMode) exitLookMode(); else enterLookMode(); }

    public void enterLookMode() {
        if (lookMode) return;
        try { if (robot == null) robot = new Robot(); }
        catch (Exception ex) { session.say("Robot 不可用，无法捕获鼠标：" + ex.getMessage()); changeListener.run(); return; }
        lookMode = true; renderer.setTarget(renderer.updateTarget());
        setCursor(blankCursor);
        requestFocusInWindow();
        recenterRobot();
        session.say("鼠标已捕获（Minecraft 式）：滑动鼠标转视角，左键挖 / 右键放当前手持方块；按 Esc 或 F 释放鼠标。");
        changeListener.run(); repaint();
    }
    public void exitLookMode() {
        if (!lookMode) return;
        lookMode = false;
        setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        session.say("鼠标已释放：可点击物品栏/按钮；点击主视图可重新捕获鼠标（或按 F）。");
        changeListener.run(); repaint();
    }
    private Point screenCenter() { Point p = getLocationOnScreen(); return new Point(p.x + getWidth() / 2, p.y + getHeight() / 2); }
    private void recenterRobot() { if (!lookMode || robot == null) return; Point c = screenCenter(); robot.mouseMove(c.x, c.y); }

    private void onLookMoved(MouseEvent e) {
        Point c = screenCenter();
        int dx = e.getXOnScreen() - c.x, dy = e.getYOnScreen() - c.y;
        if (dx == 0 && dy == 0) return;
        renderer.look(dx, dy);
        recenterRobot();
        targetListener.accept(session.targetText());
        repaint();
    }
    private void onMousePressed(MouseEvent e) {
        if (!lookMode) { enterLookMode(); return; }
        if (SwingUtilities.isLeftMouseButton(e)) session.mineTarget();
        else if (SwingUtilities.isRightMouseButton(e)) session.placeTarget();
        else return;
        targetListener.accept(session.targetText());
        changeListener.run();
        repaint();
    }
    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        renderer.render(g2, getWidth(), getHeight());
        g2.dispose();
        Graphics2D border = (Graphics2D) g.create();
        border.setColor(new Color(33, 61, 64)); border.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
        border.dispose();
    }
}

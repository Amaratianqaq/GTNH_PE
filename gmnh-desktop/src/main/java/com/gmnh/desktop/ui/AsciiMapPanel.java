package com.gmnh.desktop.ui;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.game.GameSession;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

/** 右上角小型只读 ASCII 总览（当前 Z 层、玩家 @、悬停坐标）。 */
public final class AsciiMapPanel extends JPanel {
    private final GameSession session;
    private final Consumer<String> infoListener;
    private int hoverX = -1, hoverY = -1;
    public AsciiMapPanel(GameSession session, Consumer<String> infoListener) {
        this.session = session; this.infoListener = infoListener;
        setPreferredSize(new Dimension(300, 225)); setOpaque(true); setBackground(UiKit.BG);
        addMouseMotionListener(new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) { setHover(e.getX(), e.getY()); }
            @Override public void mouseExited(MouseEvent e) { hoverX = -1; hoverY = -1; infoListener.accept("鼠标悬停 ASCII 总览查看坐标（只读）。"); repaint(); }
        });
    }
    private void setHover(int px, int py) {
        int x = (int) Math.floor(px / (double) getWidth() * session.world.width);
        int y = (int) Math.floor(py / (double) getHeight() * session.world.depth);
        if (x == hoverX && y == hoverY) return;
        hoverX = x; hoverY = y;
        String id = session.world.getBlock(x, y, session.viewZ);
        ContentDefs.BlockDef def = id == null ? null : session.content.getBlock(id);
        String name = def == null ? String.valueOf(id) : def.name();
        infoListener.accept("ASCII 总览悬停 (" + x + ", " + y + ", Z=" + session.viewZ + ") · " + name + " · 只读（挖/放在立体主视图中完成）");
        repaint();
    }
    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        int w = getWidth(), h = getHeight();
        g2.setColor(UiKit.BG); g2.fillRect(0, 0, w, h);
        double cw = w / (double) session.world.width, ch = h / (double) session.world.depth;
        for (int y = 0; y < session.world.depth; y++) for (int x = 0; x < session.world.width; x++) {
            if ((x + y) % 2 == 0) { g2.setColor(new Color(78, 110, 108, 26)); g2.fillRect((int) (x * cw), (int) (y * ch), (int) Math.ceil(cw), (int) Math.ceil(ch)); }
        }
        g2.setColor(new Color(64, 103, 102, 64));
        for (int x = 0; x <= session.world.width; x++) g2.drawLine((int) (x * cw), 0, (int) (x * cw), h);
        for (int y = 0; y <= session.world.depth; y++) g2.drawLine(0, (int) (y * ch), w, (int) (y * ch));
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int fs = Math.max(7, (int) Math.round(Math.min(cw, ch) * 0.92));
        g2.setFont(UiKit.mono(Font.BOLD, fs));
        FontMetrics fm = g2.getFontMetrics();
        for (int y = 0; y < session.world.depth; y++) for (int x = 0; x < session.world.width; x++) {
            String id = session.world.getBlock(x, y, session.viewZ);
            if (id == null || "air".equals(id)) continue;
            ContentDefs.BlockDef def = session.content.getBlock(id);
            if (def == null) continue;
            g2.setColor(new Color(def.r(), def.g(), def.b()));
            String glyph = def.glyph() == null ? "?" : def.glyph();
            int tx = (int) (x * cw + (cw - fm.stringWidth(glyph)) / 2.0);
            int ty = (int) (y * ch + (ch - fm.getHeight()) / 2.0 + fm.getAscent());
            g2.drawString(glyph, tx, ty);
        }
        if (hoverX >= 0) {
            g2.setColor(new Color(241, 197, 106, 200)); g2.drawRect((int) (hoverX * cw) + 1, (int) (hoverY * ch) + 1, (int) cw - 2, (int) ch - 2);
        }
        if (session.viewZ == session.world.tileZ()) {
            int px = session.world.tileX(), py = session.world.tileY();
            g2.setColor(UiKit.ACCENT); g2.fillRect((int) (px * cw) + 1, (int) (py * ch) + 1, (int) cw - 2, (int) ch - 2);
            g2.setColor(new Color(255, 243, 196)); g2.drawRect((int) (px * cw), (int) (py * ch), (int) cw - 1, (int) ch - 1);
            g2.setFont(UiKit.mono(Font.BOLD, Math.max(8, fs + 2))); g2.setColor(new Color(19, 22, 9));
            String at = "@"; FontMetrics fm2 = g2.getFontMetrics();
            g2.drawString(at, (int) (px * cw + (cw - fm2.stringWidth(at)) / 2.0), (int) (py * ch + (ch - fm2.getHeight()) / 2.0 + fm2.getAscent()));
        }
        g2.dispose();
    }
}

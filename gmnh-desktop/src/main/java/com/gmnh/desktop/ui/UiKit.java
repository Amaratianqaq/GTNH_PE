package com.gmnh.desktop.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.LayoutManager;

/** 深色 GMNH 主题的 Swing 小工具。 */
public final class UiKit {
    private UiKit() {}
    public static final Color BG = new Color(7, 16, 20);
    public static final Color PANEL = new Color(13, 28, 33);
    public static final Color PANEL_2 = new Color(16, 38, 43);
    public static final Color LINE = new Color(37, 65, 70);
    public static final Color TEXT = new Color(217, 231, 223);
    public static final Color MUTED = new Color(140, 167, 166);
    public static final Color ACCENT = new Color(241, 197, 106);
    public static final Color ACCENT_2 = new Color(126, 217, 195);
    public static final Color BAD = new Color(255, 156, 122);
    public static final Color GOOD = new Color(147, 224, 170);
    public static final String FONT_UI = "Microsoft YaHei UI";
    // Java 逻辑 Monospaced 含中文回退；直接指定 Cascadia Mono 会让中文变成方框。
    public static final String FONT_MONO = "Monospaced";

    public static Font ui(int style, float size) { return new Font(FONT_UI, style, Math.round(size)); }
    public static Font mono(int style, float size) { return new Font(FONT_MONO, style, Math.round(size)); }
    public static JLabel label(String text, float size, int style, Color color) {
        JLabel l = new JLabel(text); l.setFont(ui(style, size)); l.setForeground(color); return l;
    }
    public static JLabel mono(String text, float size, Color color) {
        JLabel l = new JLabel(text); l.setFont(mono(Font.PLAIN, size)); l.setForeground(color); return l;
    }
    public static JButton button(String text) {
        JButton b = new JButton(text);
        b.setFont(mono(Font.BOLD, 12f)); b.setForeground(TEXT); b.setBackground(new Color(10, 29, 33));
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(57, 92, 94)), new EmptyBorder(7, 11, 7, 11)));
        b.setFocusPainted(false); b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setOpaque(true);
        return b;
    }
    public static JButton smallButton(String text) {
        JButton b = button(text); b.setFont(mono(Font.BOLD, 11f));
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(57, 92, 94)), new EmptyBorder(4, 8, 4, 8)));
        return b;
    }
    public static JPanel card(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setBackground(PANEL);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE), new EmptyBorder(10, 10, 10, 10)));
        p.setOpaque(true);
        return p;
    }
    public static JPanel row() { JPanel p = new JPanel(); p.setOpaque(false); return p; }
    public static void styleScroll(javax.swing.JScrollPane sp) {
        sp.setBorder(BorderFactory.createLineBorder(LINE));
        sp.getViewport().setBackground(new Color(8, 24, 29));
        sp.setBackground(new Color(8, 24, 29));
    }
    public static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}

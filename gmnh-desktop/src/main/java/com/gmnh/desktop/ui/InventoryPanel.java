package com.gmnh.desktop.ui;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.game.GameSession;
import com.gmnh.desktop.game.Inventory;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

/** 9格物品栏 + 27格背包。点击选择；Shift+点击物品栏槽移到背包；点击背包槽移回物品栏。 */
public final class InventoryPanel extends JPanel {
    private final GameSession session;
    private final Runnable onChange;
    private final JLabel handLabel = UiKit.mono("手持：—", 11f, UiKit.ACCENT);
    private final JPanel hotbar = new JPanel(new GridLayout(1, 9, 5, 5));
    private final JPanel backpack = new JPanel(new GridLayout(3, 9, 4, 4));
    private final JButton backpackToggle = UiKit.smallButton("收起背包（E）");
    private boolean backpackVisible = true;

    public InventoryPanel(GameSession session, Runnable onChange) {
        this.session = session; this.onChange = onChange;
        setLayout(new BorderLayout(0, 7)); setOpaque(false);
        JPanel top = new JPanel(new BorderLayout()); top.setOpaque(false);
        top.add(UiKit.label("物品栏与背包", 14f, Font.BOLD, new Color(243, 232, 203)), BorderLayout.WEST);
        top.add(handLabel, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        JPanel body = new JPanel(); body.setOpaque(false); body.setLayout(new javax.swing.BoxLayout(body, javax.swing.BoxLayout.Y_AXIS));
        JPanel hs = new JPanel(new BorderLayout()); hs.setOpaque(false);
        hs.add(UiKit.label("物品栏 · 点击选择 / Shift+点击移到背包 / 1–9", 10f, Font.PLAIN, UiKit.MUTED), BorderLayout.WEST);
        hs.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 4, 0));
        body.add(hs);
        hotbar.setOpaque(false); body.add(hotbar);
        JPanel bs = new JPanel(new BorderLayout()); bs.setOpaque(false);
        bs.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 0, 4, 0));
        bs.add(UiKit.label("背包 · 点击有物品的槽放回物品栏", 10f, Font.PLAIN, UiKit.MUTED), BorderLayout.WEST);
        backpackToggle.setFont(UiKit.mono(Font.BOLD, 10f));
        backpackToggle.addActionListener(e -> toggleBackpack());
        bs.add(backpackToggle, BorderLayout.EAST);
        body.add(bs);
        backpack.setOpaque(false); body.add(backpack);
        add(body, BorderLayout.CENTER);
        rebuild();
    }
    public boolean isBackpackVisible() { return backpackVisible; }
    public void toggleBackpack() {
        backpackVisible = !backpackVisible;
        backpack.setVisible(backpackVisible);
        backpackToggle.setText(backpackVisible ? "收起背包（E）" : "打开背包（E）");
        revalidate(); repaint();
    }
    public void rebuild() {
        Inventory inv = session.inventory;
        hotbar.removeAll();
        for (int i = 0; i < inv.hotbarSize; i++) hotbar.add(makeSlot(inv.getSlot(i), i, true, i == inv.selected()));
        backpack.removeAll();
        for (int i = 0; i < inv.backpackSize; i++) backpack.add(makeSlot(inv.getSlot(inv.hotbarSize + i), inv.hotbarSize + i, false, false));
        Inventory.Slot sel = inv.selectedSlot();
        ContentDefs.ItemDef def = sel == null ? null : session.content.getItem(sel.itemId);
        handLabel.setText(sel == null ? "手持 [" + (inv.selected() + 1) + "] 空" : "手持 [" + (inv.selected() + 1) + "] " + (def == null ? sel.itemId : def.name()) + " ×" + sel.count + (def != null && def.placeBlock() != null ? " → " + def.placeBlock() : " · 不可放置"));
        handLabel.setForeground(sel == null ? UiKit.MUTED : UiKit.ACCENT);
        hotbar.revalidate(); hotbar.repaint(); backpack.revalidate(); backpack.repaint();
    }
    private JButton makeSlot(Inventory.Slot slot, int index, boolean hotbarSlot, boolean selected) {
        SlotButton b = new SlotButton(slot, index, hotbarSlot, selected);
        b.addActionListener(e -> onClick(index, hotbarSlot, e));
        return b;
    }
    private void onClick(int index, boolean hotbarSlot, java.awt.event.ActionEvent event) {
        Inventory inv = session.inventory;
        Inventory.Slot slot = inv.getSlot(index);
        boolean shift = (event.getModifiers() & java.awt.event.InputEvent.SHIFT_DOWN_MASK) != 0;
        if (hotbarSlot) {
            if (shift && slot != null) {
                int dest = inv.findDestination(slot.itemId, inv.hotbarSize, inv.totalSize());
                if (dest < 0) { session.say("背包没有空位，无法移动。"); onChange.run(); return; }
                inv.moveStack(index, dest);
                session.say("将物品栏第 " + (index + 1) + " 格移到背包第 " + (dest - inv.hotbarSize + 1) + " 格。");
                onChange.run(); return;
            }
            inv.select(index);
            Inventory.Slot s = inv.selectedSlot();
            session.say("手持：" + (s == null ? "空" : itemName(s.itemId) + " ×" + s.count) + "（物品栏第 " + (index + 1) + " 格）。");
            onChange.run(); return;
        }
        if (slot == null) return;
        int dest = inv.findDestination(slot.itemId, 0, inv.hotbarSize);
        if (dest < 0) { session.say("物品栏没有空位或可堆叠槽，无法放回物品栏。"); onChange.run(); return; }
        inv.moveStack(index, dest); inv.select(dest);
        Inventory.Slot s = inv.selectedSlot();
        session.say("背包物品移到物品栏第 " + (dest + 1) + " 格并选中：" + (s == null ? "空" : itemName(s.itemId) + " ×" + s.count) + "。");
        onChange.run();
    }
    private String itemName(String id) {
        ContentDefs.ItemDef d = session.content.getItem(id); return d == null ? id : d.name();
    }

    /** 自绘槽位：字形、槽号、数量、选中金边、悬停高亮。 */
    private final class SlotButton extends JButton {
        private final Inventory.Slot slot;
        private final int index;
        private final boolean hotbarSlot;
        private final boolean selected;
        SlotButton(Inventory.Slot slot, int index, boolean hotbarSlot, boolean selected) {
            this.slot = slot; this.index = index; this.hotbarSlot = hotbarSlot; this.selected = selected;
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false); setOpaque(false);
            setRolloverEnabled(true); setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(hotbarSlot ? 34 : 30, hotbarSlot ? 40 : 34));
            ContentDefs.ItemDef def = slot == null ? null : session.content.getItem(slot.itemId);
            String title = (index + 1) + " · " + (slot == null ? "空槽" : (def == null ? slot.itemId : def.name()) + " ×" + slot.count) + (def != null && def.placeBlock() != null ? " · 放置 " + def.placeBlock() : "");
            setToolTipText(title);
            addMouseListener(new MouseAdapter() { });
        }
        @Override public void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            Color bg = selected ? new Color(20, 36, 31) : (getModel().isRollover() ? new Color(15, 40, 44) : new Color(8, 25, 29));
            g.setColor(bg);
            g.fill(new RoundRectangle2D.Double(0, 0, w - 1, h - 1, 8, 8));
            Color border = selected ? UiKit.ACCENT : (getModel().isRollover() ? new Color(126, 207, 186) : new Color(53, 88, 90));
            g.setColor(border); g.setStroke(new java.awt.BasicStroke(selected ? 2f : 1f));
            g.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 2, h - 2, 8, 8));
            Font numFont = UiKit.mono(Font.BOLD, Math.max(8, Math.round(h * 0.19)));
            g.setFont(numFont); g.setColor(new Color(82, 116, 115));
            String no = String.valueOf(hotbarSlot ? index + 1 : index + 1 - session.inventory.hotbarSize + 1);
            g.drawString(no, 4, g.getFontMetrics().getAscent() + 1);
            if (slot != null) {
                ContentDefs.ItemDef def = session.content.getItem(slot.itemId);
                Color color = def == null || def.color() == null || def.color().length < 3 ? UiKit.TEXT : new Color(def.color()[0], def.color()[1], def.color()[2]);
                String glyph = def == null || def.glyph() == null ? "?" : def.glyph();
                Font gf = UiKit.mono(Font.BOLD, Math.max(12, Math.round(h * 0.48)));
                g.setFont(gf); FontMetrics fm = g.getFontMetrics();
                g.setColor(color);
                g.drawString(glyph, (w - fm.stringWidth(glyph)) / 2, (h + fm.getAscent() - fm.getDescent()) / 2 - 1);
                g.setFont(UiKit.mono(Font.BOLD, Math.max(8, Math.round(h * 0.24))));
                g.setColor(new Color(243, 232, 203));
                String c = String.valueOf(slot.count); FontMetrics cf = g.getFontMetrics();
                g.drawString(c, w - cf.stringWidth(c) - 3, h - 3);
            }
            g.dispose();
        }
    }
}

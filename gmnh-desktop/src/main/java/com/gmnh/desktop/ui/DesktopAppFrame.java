package com.gmnh.desktop.ui;

import com.gmnh.desktop.content.ContentRegistry;
import com.gmnh.desktop.game.GameSession;
import com.gmnh.desktop.render.PerspectiveRenderer;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** GMNH 桌面主窗口：Swing/Java2D；Minecraft 式第一/第三人称、连续移动与物品栏。 */
public final class DesktopAppFrame extends JFrame {
    private final ContentRegistry content;
    private final GameSession session;
    private final PreviewPanel preview;
    private final IsoInspectPanel isoInspect;
    private final AsciiMapPanel asciiMap;
    private final InventoryPanel inventoryPanel;
    private final ContentBrowserPanel contentPanel;
    private final CardLayout cards = new CardLayout();
    private final JPanel cardsPanel = new JPanel(cards);
    private final JButton gameTab = UiKit.button("游戏");
    private final JButton tablesTab = UiKit.button("内容表");
    private final JButton lookBtn = UiKit.button("捕获鼠标（F）");
    private final JButton viewModeBtn = UiKit.button("视角：第一人称（F5）");
    private final JLabel zLabel = UiKit.mono("Z=4", 12f, UiKit.ACCENT);
    private final JLabel playerState = UiKit.mono("—", 12f, UiKit.ACCENT);
    private final JLabel stoneCount = UiKit.mono("—", 14f, UiKit.ACCENT);
    private final JLabel worldSize = UiKit.mono("—", 14f, UiKit.ACCENT);
    private final JLabel foundLabel = UiKit.mono("—", 14f, UiKit.ACCENT);
    private final JLabel asciiInfo = UiKit.label("鼠标悬停 ASCII 总览查看坐标（只读）。", 10.5f, Font.PLAIN, UiKit.MUTED);
    private final JLabel viewLabel = UiKit.mono("—", 11f, UiKit.ACCENT);
    private final JTextArea targetLabel = new JTextArea("准星未对准方块…");
    private final JTextArea messageLabel = new JTextArea("初始化完成。");
    private final Timer gameTimer;
    private final Set<Integer> keysDown = new HashSet<>();
    private boolean gameTabActive = true;

    public DesktopAppFrame() {
        super("GMNH · 离线桌面版 · Java 21 + Swing/Java2D");
        this.content = ContentRegistry.loadDefault();
        this.session = new GameSession(content);
        this.session.say("GMNH Java 桌面版：点击主视图捕获鼠标（Minecraft 式）；W/A/S/D 连续移动，Space 跳跃，F5 切换第一/第三人称；左键挖 / 右键放当前手持方块；1–9 选物品栏，E 开关背包。");
        this.preview = new PreviewPanel(session, targetLabel::setText, this::refreshAll);
        this.isoInspect = new IsoInspectPanel(session, this::refreshAll);
        this.asciiMap = new AsciiMapPanel(session, asciiInfo::setText);
        this.inventoryPanel = new InventoryPanel(session, this::refreshAll);
        this.contentPanel = new ContentBrowserPanel(session);
        // 新的右侧栏在 ASCII 地图下方再放摄像机视角；默认先收紧背包，按 E 展开，避免遮挡相机。
        if (inventoryPanel.isBackpackVisible()) inventoryPanel.toggleBackpack();
        asciiMap.setPreferredSize(new Dimension(300, 145));
        // 右侧局部 7³ 检视面板默认折叠背包，避免把剖切/编辑控件挤出视口。
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1500, 1000); setMinimumSize(new Dimension(1120, 720));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        getContentPane().setBackground(UiKit.BG);
        add(buildHeader(), BorderLayout.NORTH);
        cardsPanel.setOpaque(false);
        cardsPanel.add(buildGameTab(), "game");
        cardsPanel.add(contentPanel, "tables");
        add(cardsPanel, BorderLayout.CENTER);
        styleTextArea(targetLabel, 11f, UiKit.ACCENT);
        targetLabel.setRows(1);
        styleTextArea(messageLabel, 11f, UiKit.MUTED);
        messageLabel.setRows(2);
        gameTab.addActionListener(e -> showTab("game"));
        tablesTab.addActionListener(e -> showTab("tables"));
        installDispatcher();
        addWindowFocusListener(new WindowAdapter() {
            @Override public void windowLostFocus(WindowEvent e) {
                keysDown.clear();
                session.velocityX = 0; session.velocityY = 0;
                if (preview.isLookMode()) { preview.exitLookMode(); refreshAll(); }
            }
        });
        gameTimer = new Timer(25, e -> onTick());
        gameTimer.start();
        refreshAll();
    }

    private void styleTextArea(JTextArea a, float size, Color color) {
        a.setEditable(false); a.setLineWrap(true); a.setWrapStyleWord(true);
        a.setOpaque(false); a.setForeground(color); a.setFont(UiKit.mono(Font.PLAIN, size));
        a.setBorder(new EmptyBorder(2, 2, 2, 2)); a.setFocusable(false); a.setCaretColor(color);
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setBackground(UiKit.BG); header.setBorder(new EmptyBorder(14, 22, 8, 22));
        JPanel left = new JPanel(); left.setOpaque(false); left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiKit.label("GMNH", 30f, Font.BOLD, UiKit.ACCENT));
        left.add(UiKit.label("离线桌面版 · Java 21 + Swing/Java2D · 不依赖浏览器、网页或局域网", 12f, Font.PLAIN, UiKit.ACCENT_2));
        left.add(Box.createVerticalStrut(4));
        left.add(UiKit.label("Minecraft 式视角：点击主视图捕获鼠标 · F5 第一/第三人称 · W/A/S/D 连续移动（double 坐标 + AABB 碰撞）· Space 跳 1 格 · 重力 · 9+27 格物品栏/背包", 11f, Font.PLAIN, UiKit.MUTED));
        header.add(left, BorderLayout.CENTER);
        JPanel nav = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 0)); nav.setOpaque(false);
        gameTab.setPreferredSize(new Dimension(90, 34)); tablesTab.setPreferredSize(new Dimension(120, 34));
        nav.add(gameTab); nav.add(tablesTab);
        header.add(nav, BorderLayout.EAST);
        return header;
    }

    private JPanel buildGameTab() {
        JPanel root = new JPanel(new BorderLayout(0, 8));
        root.setOpaque(false); root.setBorder(new EmptyBorder(6, 20, 14, 20));
        JPanel main = new JPanel(new BorderLayout(12, 0)); main.setOpaque(false);
        main.add(preview, BorderLayout.CENTER);
        main.add(buildSidebar(), BorderLayout.EAST);
        root.add(main, BorderLayout.CENTER);
        root.add(buildBottomBar(), BorderLayout.SOUTH);
        return root;
    }

    private JComponent buildSidebar() {
        JPanel side = new JPanel(); side.setOpaque(false);
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));

        JPanel mapCard = UiKit.card(new BorderLayout(0, 5));
        JPanel mapHead = new JPanel(new BorderLayout()); mapHead.setOpaque(false);
        mapHead.add(UiKit.label("ASCII 主屏 · 只读总览", 12f, Font.BOLD, UiKit.ACCENT_2), BorderLayout.WEST);
        mapHead.add(zLabel, BorderLayout.EAST);
        mapCard.add(mapHead, BorderLayout.NORTH);
        mapCard.add(asciiMap, BorderLayout.CENTER);
        JPanel mapFoot = new JPanel(new BorderLayout(0, 2)); mapFoot.setOpaque(false);
        JPanel zrow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0)); zrow.setOpaque(false);
        JButton zd = UiKit.smallButton("Z−"), zu = UiKit.smallButton("Z+");
        zd.addActionListener(e -> changeViewZ(-1)); zu.addActionListener(e -> changeViewZ(1));
        zrow.add(zd); zrow.add(zu);
        mapFoot.add(zrow, BorderLayout.NORTH); mapFoot.add(asciiInfo, BorderLayout.SOUTH);
        mapCard.add(mapFoot, BorderLayout.SOUTH);
        mapCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(mapCard); side.add(Box.createVerticalStrut(8));

        JPanel inspectCard = UiKit.card(new BorderLayout(0, 5));
        inspectCard.add(UiKit.label("摄像机视角 · 7×7×7 局部检视（可剖切）", 12f, Font.BOLD, UiKit.ACCENT_2), BorderLayout.NORTH);
        inspectCard.add(isoInspect, BorderLayout.CENTER);
        inspectCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(inspectCard); side.add(Box.createVerticalStrut(8));

        JPanel invCard = UiKit.card(new BorderLayout());
        invCard.add(inventoryPanel, BorderLayout.CENTER);
        invCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        side.add(invCard); side.add(Box.createVerticalStrut(8));

        side.add(Box.createVerticalGlue());
        side.setPreferredSize(new Dimension(368, side.getPreferredSize().height));

        JScrollPane scroll = new JScrollPane(side, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null); scroll.setOpaque(false); scroll.getViewport().setOpaque(false);
        scroll.setPreferredSize(new Dimension(396, 600));
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        return scroll;
    }
    private JPanel buildBottomBar() {
        JPanel bottom = new JPanel(new BorderLayout(0, 3)); bottom.setOpaque(false);
        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 4)); controls.setOpaque(false);
        lookBtn.setForeground(UiKit.ACCENT); lookBtn.addActionListener(e -> { preview.toggleLookMode(); refreshAll(); });
        viewModeBtn.addActionListener(e -> cycleViewMode());
        JButton vr = UiKit.button("重置视角");
        JButton reset = UiKit.button("重置地图 & 库存");
        JButton kiln = UiKit.button("在西南方放置测试石窑");
        vr.addActionListener(e -> { session.renderer.resetView(); session.say("视角已重置：第一人称，yaw -45°，pitch -20°。"); refreshAll(); });
        reset.addActionListener(e -> { session.resetEverything(); refreshAll(); });
        kiln.addActionListener(e -> { session.stampKiln(); refreshAll(); });
        for (JButton b : new JButton[]{lookBtn, viewModeBtn, vr, reset, kiln}) controls.add(b);
        JPanel rightView = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 8)); rightView.setOpaque(false);
        rightView.add(viewLabel); controls.add(rightView);
        bottom.add(controls, BorderLayout.NORTH);
        JPanel statusStrip = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0)); statusStrip.setOpaque(false);
        statusStrip.add(UiKit.label("玩家脚底坐标/状态:", 10f, Font.PLAIN, UiKit.MUTED)); statusStrip.add(playerState);
        statusStrip.add(UiKit.label("背包石头:", 10f, Font.PLAIN, UiKit.MUTED)); statusStrip.add(stoneCount);
        statusStrip.add(UiKit.label("世界:", 10f, Font.PLAIN, UiKit.MUTED)); statusStrip.add(worldSize);
        statusStrip.add(UiKit.label("已检测多方块:", 10f, Font.PLAIN, UiKit.MUTED)); statusStrip.add(foundLabel);
        bottom.add(statusStrip, BorderLayout.CENTER);
        JPanel texts = new JPanel(new BorderLayout(0, 2)); texts.setOpaque(false);
        targetLabel.setOpaque(true); targetLabel.setBackground(UiKit.BG);
        targetLabel.setBorder(new EmptyBorder(4, 7, 4, 7));
        texts.add(targetLabel, BorderLayout.NORTH);
        JScrollPane msgSp = new JScrollPane(messageLabel);
        msgSp.setBorder(BorderFactory.createLineBorder(UiKit.LINE)); msgSp.setPreferredSize(new Dimension(10, 42));
        msgSp.setOpaque(false); msgSp.getViewport().setOpaque(false);
        msgSp.setVerticalScrollBarPolicy(javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        msgSp.setHorizontalScrollBarPolicy(javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        texts.add(msgSp, BorderLayout.CENTER);
        bottom.add(texts, BorderLayout.SOUTH);
        return bottom;
    }

    public void showTab(String name) {
        if (!"game".equals(name)) {
            if (preview.isLookMode()) preview.exitLookMode();
            keysDown.clear();
        }
        gameTabActive = "game".equals(name);
        cards.show(cardsPanel, name);
        styleNav();
        refreshAll();
    }
    private void styleNav() {
        styleTab(gameTab, gameTabActive); styleTab(tablesTab, !gameTabActive);
    }
    private void styleTab(JButton b, boolean active) {
        b.setOpaque(true);
        if (active) { b.setBackground(UiKit.ACCENT); b.setForeground(new Color(22, 25, 13)); b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(UiKit.ACCENT), new EmptyBorder(7, 14, 7, 14))); }
        else { b.setBackground(new Color(10, 29, 33)); b.setForeground(UiKit.TEXT); b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(57, 92, 94)), new EmptyBorder(7, 14, 7, 14))); }
    }
    private void changeViewZ(int delta) {
        session.viewZ = Math.max(0, Math.min(session.world.height - 1, session.viewZ + delta));
        refreshAll();
    }
    private void cycleViewMode() {
        session.renderer.cycleViewMode();
        session.say("视角：" + session.renderer.viewMode().label + "（F5 循环：第一人称 → 第三人称背后 → 第三人称正面）。");
        refreshAll();
    }

    /** 每帧更新坐标/准星/消息/相机缩略，不重建物品栏按钮。 */
    private void refreshLight() {
        zLabel.setText("Z=" + session.viewZ);
        playerState.setText(String.format(Locale.ROOT, "%.2f, %.2f, %.2f · %s", session.world.playerX, session.world.playerY, session.world.playerZ, session.onGround ? "站立" : "空中"));
        stoneCount.setText("×" + session.inventory.count("stone"));
        worldSize.setText(session.world.width + "×" + session.world.depth + "×" + session.world.height);
        foundLabel.setText(session.found.isEmpty() ? "0" : session.found.size() + "（" + session.found.get(0).name() + "）");
        asciiInfo.setText((session.viewZ == session.world.tileZ() ? "玩家所在层" : "观察层（玩家在 Z=" + session.world.tileZ() + "）") + " · 只读总览");
        lookBtn.setText(preview.isLookMode() ? "释放鼠标（Esc）" : "捕获鼠标（F）");
        lookBtn.setForeground(preview.isLookMode() ? UiKit.ACCENT : UiKit.TEXT);
        viewModeBtn.setText("视角：" + session.renderer.viewMode().label + "（F5）");
        targetLabel.setText(session.targetText());
        messageLabel.setText(session.message());
        viewLabel.setText(String.format(Locale.ROOT, "yaw %.1f° · pitch %+.1f°", ((session.renderer.yaw() % 360) + 360) % 360, session.renderer.pitchDeg()));
        isoInspect.syncFromWorld();
        preview.repaint(); isoInspect.repaintIso(); asciiMap.repaint();
    }
    private void refreshAll() {
        refreshLight();
        inventoryPanel.rebuild();
    }

    private void onTick() {
        long now = System.currentTimeMillis();
        double forward = (keysDown.contains(KeyEvent.VK_W) ? 1 : 0) - (keysDown.contains(KeyEvent.VK_S) ? 1 : 0);
        double strafe = (keysDown.contains(KeyEvent.VK_D) ? 1 : 0) - (keysDown.contains(KeyEvent.VK_A) ? 1 : 0);
        GameSession.MoveInput in = new GameSession.MoveInput(forward, strafe,
                keysDown.contains(KeyEvent.VK_SPACE), keysDown.contains(KeyEvent.VK_CONTROL), keysDown.contains(KeyEvent.VK_SHIFT));
        if (gameTabActive) session.advance(now, in);
        refreshLight();
    }

    private void installDispatcher() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(new KeyEventDispatcher() {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                int code = e.getKeyCode();
                if (e.getID() == KeyEvent.KEY_RELEASED) {
                    keysDown.remove(code);
                    return false;
                }
                if (e.getID() != KeyEvent.KEY_PRESSED) return false;
                if (keysDown.contains(code)) return false;
                keysDown.add(code);
                Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                boolean textFocus = focus instanceof JTextField || focus instanceof JTextArea;
                if (code == KeyEvent.VK_ESCAPE && preview.isLookMode()) { preview.exitLookMode(); refreshAll(); return true; }
                if (textFocus) return false;
                if (!gameTabActive) return false;
                if (code == KeyEvent.VK_F) { preview.toggleLookMode(); refreshAll(); return true; }
                if (code == KeyEvent.VK_F5) { cycleViewMode(); return true; }
                if (code >= KeyEvent.VK_1 && code <= KeyEvent.VK_9) {
                    int i = code - KeyEvent.VK_1; session.inventory.select(i);
                    var s = session.inventory.selectedSlot();
                    session.say("手持：" + (s == null ? "空" : (session.content.getItem(s.itemId) == null ? s.itemId : session.content.getItem(s.itemId).name()) + " ×" + s.count) + "（物品栏第 " + (i + 1) + " 格）。");
                    refreshAll(); return true;
                }
                if (code == KeyEvent.VK_E) { inventoryPanel.toggleBackpack(); refreshAll(); return true; }
                if (code == KeyEvent.VK_OPEN_BRACKET) { changeViewZ(-1); return true; }
                if (code == KeyEvent.VK_CLOSE_BRACKET) { changeViewZ(1); return true; }
                if (code == KeyEvent.VK_W || code == KeyEvent.VK_A || code == KeyEvent.VK_S || code == KeyEvent.VK_D || code == KeyEvent.VK_SPACE || code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_CONTROL) {
                    if (preview.isLookMode() || code == KeyEvent.VK_W || code == KeyEvent.VK_A || code == KeyEvent.VK_S || code == KeyEvent.VK_D || code == KeyEvent.VK_SPACE) onTick();
                    return true;
                }
                return false;
            }
        });
    }

    /** 用于自动验收：Swing 自身绘制到图片，不抓屏，因此不受其他窗口遮挡。 */
    public void saveScreenshot(File file) throws IOException {
        JComponent root = getRootPane();
        BufferedImage img = new BufferedImage(Math.max(1, root.getWidth()), Math.max(1, root.getHeight()), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        root.paintAll(g); g.dispose();
        ImageIO.write(img, "png", file);
    }
    public GameSession session() { return session; }
    public PreviewPanel previewPanel() { return preview; }
    public IsoInspectPanel isoInspectPanel() { return isoInspect; }
}

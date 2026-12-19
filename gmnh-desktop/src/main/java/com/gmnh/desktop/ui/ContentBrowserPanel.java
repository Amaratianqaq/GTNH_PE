package com.gmnh.desktop.ui;

import com.gmnh.desktop.content.ContentDefs;
import com.gmnh.desktop.content.ContentRegistry;
import com.gmnh.desktop.content.NormalizedMultiblock;
import com.gmnh.desktop.game.GameSession;

import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** 内容表页签：方块搜索/详情、物品表、配方表、多方块结构（全部读桌面版内置 JSON 资源）。 */
public final class ContentBrowserPanel extends JPanel {
    private final GameSession session;
    private final ContentRegistry content;
    private final DefaultListModel<String> blockListModel = new DefaultListModel<>();
    private final JList<String> blockList = new JList<>(blockListModel);
    private final JTextArea blockDetail = area(13f);
    private final JTextField blockSearch = new JTextField();
    private List<ContentDefs.BlockDef> blockResults = List.of();
    private final JLabel summary = UiKit.mono("", 12f, UiKit.ACCENT_2);

    public ContentBrowserPanel(GameSession session) {
        this.session = session; this.content = session.content;
        setLayout(new BorderLayout(0, 10)); setOpaque(false);
        setBorder(new EmptyBorder(14, 18, 16, 18));
        ContentRegistry.Summary s = content.summary();
        JPanel top = new JPanel(new BorderLayout()); top.setOpaque(false);
        top.add(UiKit.label("内容表 · 已迁移进 Java 桌面版", 19f, Font.BOLD, new Color(243, 232, 203)), BorderLayout.WEST);
        summary.setText(s.blocks() + " blocks · " + s.items() + " items · " + s.recipes() + " recipes · " + s.multiblocks() + " multiblocks");
        top.add(summary, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UiKit.ui(Font.BOLD, 13f));
        tabs.addTab("方块库", buildBlocksTab());
        tabs.addTab("物品表", buildItemsTab());
        tabs.addTab("配方表", buildRecipesTab());
        tabs.addTab("多方块", buildMultiblockTab());
        add(tabs, BorderLayout.CENTER);
    }
    private static JTextArea area(float size) {
        JTextArea a = new JTextArea(); a.setEditable(false); a.setLineWrap(true); a.setWrapStyleWord(true);
        a.setBackground(new Color(8, 24, 29)); a.setForeground(UiKit.TEXT); a.setCaretColor(UiKit.ACCENT);
        a.setFont(UiKit.mono(Font.PLAIN, size)); a.setBorder(new EmptyBorder(10, 12, 10, 12));
        return a;
    }
    private JPanel buildBlocksTab() {
        JPanel root = new JPanel(new BorderLayout(8, 8)); root.setOpaque(false); root.setBorder(new EmptyBorder(10, 4, 4, 4));
        JPanel north = new JPanel(new BorderLayout(8, 0)); north.setOpaque(false);
        blockSearch.setBackground(new Color(8, 24, 29)); blockSearch.setForeground(UiKit.TEXT); blockSearch.setCaretColor(UiKit.ACCENT);
        blockSearch.setFont(UiKit.mono(Font.PLAIN, 13f)); blockSearch.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createLineBorder(UiKit.LINE), new EmptyBorder(7, 9, 7, 9)));
        blockSearch.setToolTipText("搜索 id、中文名、类别、标签、描述；多个词用空格分隔");
        blockSearch.addKeyListener(new KeyAdapter() { @Override public void keyReleased(KeyEvent e) { refreshBlockList(); } });
        north.add(blockSearch, BorderLayout.CENTER);
        north.add(UiKit.mono("id / 中文名 / 类别 / 标签 / 描述，按空格分词", 10f, UiKit.MUTED), BorderLayout.SOUTH);
        root.add(north, BorderLayout.NORTH);
        blockList.setBackground(new Color(8, 24, 29)); blockList.setForeground(UiKit.TEXT); blockList.setSelectionBackground(new Color(35, 67, 63));
        blockList.setFont(UiKit.mono(Font.PLAIN, 13f)); blockList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        blockList.setFixedCellHeight(25);
        blockList.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showBlockDetail(); });
        JScrollPane left = new JScrollPane(blockList); UiKit.styleScroll(left); left.setPreferredSize(new Dimension(300, 500));
        JScrollPane right = new JScrollPane(blockDetail); UiKit.styleScroll(right);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setBorder(null); split.setDividerLocation(310); split.setResizeWeight(0.28); split.setOpaque(false);
        root.add(split, BorderLayout.CENTER);
        refreshBlockList();
        return root;
    }
    private void refreshBlockList() {
        blockResults = content.searchBlocks(blockSearch.getText(), "", "", true, 64);
        blockListModel.clear();
        for (ContentDefs.BlockDef b : blockResults) blockListModel.addElement(b.name() + "   " + b.id());
        if (!blockResults.isEmpty()) blockList.setSelectedIndex(0); else blockDetail.setText("没有匹配的方块。");
    }
    private void showBlockDetail() {
        int i = blockList.getSelectedIndex();
        if (i < 0 || i >= blockResults.size()) return;
        ContentDefs.BlockDef b = blockResults.get(i);
        String tags = b.tags() == null ? "" : String.join(" · ", b.tags());
        String colors = b.color() == null ? "" : b.color()[0] + ", " + b.color()[1] + ", " + b.color()[2];
        blockDetail.setText(b.name() + "  [" + b.id() + "]\n\n类别: " + b.category() + "\n实体: " + (b.solid() ? "是" : "否") + "   透明: " + Boolean.TRUE.equals(b.transparent()) + "\n字形: " + b.glyph() + "   颜色: " + colors + "\n标签: " + tags + "\n\n" + (b.description() == null ? "" : b.description()) + "\n\n[从网页原型 content/blocks.json 迁移的同一批方块定义]");
        blockDetail.setCaretPosition(0);
    }
    private JPanel tableTab(JTable table) {
        JPanel root = new JPanel(new BorderLayout()); root.setOpaque(false); root.setBorder(new EmptyBorder(10, 4, 4, 4));
        table.setBackground(new Color(8, 24, 29)); table.setForeground(UiKit.TEXT); table.setGridColor(new Color(37, 65, 70));
        table.setFont(UiKit.mono(Font.PLAIN, 12f)); table.setSelectionBackground(new Color(35, 67, 63)); table.setSelectionForeground(UiKit.TEXT);
        table.setRowHeight(25); table.setFillsViewportHeight(true); table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        table.getTableHeader().setBackground(new Color(16, 38, 43)); table.getTableHeader().setForeground(UiKit.ACCENT_2);
        table.getTableHeader().setFont(UiKit.mono(Font.BOLD, 12f));
        table.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
            @Override public java.awt.Component getTableCellRendererComponent(JTable t, Object value, boolean sel, boolean focus, int row, int column) {
                java.awt.Component c = super.getTableCellRendererComponent(t, value, sel, focus, row, column);
                if (!sel) { c.setBackground(row % 2 == 0 ? new Color(8, 24, 29) : new Color(10, 28, 33)); c.setForeground(UiKit.TEXT); }
                return c;
            }
        });
        JScrollPane sp = new JScrollPane(table); UiKit.styleScroll(sp); root.add(sp, BorderLayout.CENTER);
        return root;
    }
    private JPanel buildItemsTab() {
        DefaultTableModel m = new DefaultTableModel(new String[]{"物品 ID", "名称", "类别", "堆叠", "放置方块", "说明"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (ContentDefs.ItemDef it : content.allItems()) m.addRow(new Object[]{it.id(), it.name(), it.category(), it.stackSize(), it.placeBlock() == null ? "—" : it.placeBlock(), it.description()});
        JTable table = new JTable(m);
        table.getColumnModel().getColumn(0).setPreferredWidth(160); table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(85); table.getColumnModel().getColumn(3).setPreferredWidth(45);
        table.getColumnModel().getColumn(4).setPreferredWidth(150);
        return tableTab(table);
    }
    private JPanel buildRecipesTab() {
        DefaultTableModel m = new DefaultTableModel(new String[]{"配方", "工作站", "输入", "输出", "时长", "能源/tick"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        for (ContentDefs.RecipeDef r : content.allRecipes()) {
            m.addRow(new Object[]{r.name() + "  [" + r.id() + "]", station(r.station()), refs(r.inputs()), refs(r.outputs()), r.durationTicks() + " tick", String.valueOf(r.energyPerTick())});
        }
        JTable table = new JTable(m);
        table.getColumnModel().getColumn(0).setPreferredWidth(190); table.getColumnModel().getColumn(1).setPreferredWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(200); table.getColumnModel().getColumn(3).setPreferredWidth(200);
        table.getColumnModel().getColumn(4).setPreferredWidth(65); table.getColumnModel().getColumn(5).setPreferredWidth(60);
        return tableTab(table);
    }
    private String station(String id) {
        if ("hand".equals(id)) return "手工";
        if ("crafting_table".equals(id)) return "工作台";
        NormalizedMultiblock m = content.getMultiblock(id); return m == null ? id : m.name;
    }
    private String refs(List<ContentDefs.RecipeRef> refs) {
        StringBuilder sb = new StringBuilder();
        for (ContentDefs.RecipeRef r : refs) {
            ContentDefs.ItemDef d = content.getItem(r.item());
            if (sb.length() > 0) sb.append(" + ");
            sb.append(d == null ? r.item() : d.name()).append(" ×").append(r.count());
        }
        return sb.toString();
    }
    private JPanel buildMultiblockTab() {
        JPanel root = new JPanel(new BorderLayout()); root.setOpaque(false); root.setBorder(new EmptyBorder(10, 4, 4, 4));
        JTextArea a = area(13f);
        StringBuilder sb = new StringBuilder();
        for (NormalizedMultiblock m : content.allMultiblocks()) {
            sb.append(m.name).append("  [").append(m.id).append("]\n");
            sb.append(m.width).append("×").append(m.depth).append("×").append(m.height).append(" (W×D×H) · 控制器局部 (")
                    .append(m.controller.x()).append(",").append(m.controller.y()).append(",").append(m.controller.z()).append(") · 控制器方块 ")
                    .append(String.join(", ", m.controllerBlockIds)).append(" · 朝向 ").append(m.facings).append("\n\n");
            sb.append("pattern（z 从上到下；每层行从北到南，行内从西到东）：\n");
            List<List<String>> layers = m.definition.pattern().layers();
            for (int z = layers.size() - 1; z >= 0; z--) {
                sb.append("z=").append(z).append("\n");
                for (String row : layers.get(z)) sb.append(row).append("\n");
                sb.append("\n");
            }
            sb.append("角色 / 接受方块：\n");
            for (var e : m.definition.parts().entrySet()) {
                ContentDefs.Part p = e.getValue();
                sb.append("  ").append(e.getKey()).append(" ").append(p.label()).append(" · ").append(p.role()).append(" · ");
                if (p.accept().blocks() != null) sb.append(String.join(", ", p.accept().blocks()));
                if (p.accept().tags() != null) sb.append(" tags=").append(p.accept().tags());
                sb.append("\n");
            }
            sb.append("minimums: ").append(m.minimums).append("   minBlockCounts: ").append(m.minBlockCounts).append("\n");
            sb.append(m.definition.notes() == null ? "" : m.definition.notes()).append("\n");
        }
        a.setText(sb.toString()); a.setCaretPosition(0);
        JScrollPane sp = new JScrollPane(a); UiKit.styleScroll(sp); root.add(sp, BorderLayout.CENTER);
        return root;
    }
}

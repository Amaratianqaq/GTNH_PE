package com.gmnh.desktop.content;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 注册时规范化的多方块（从下到上的 layers → 绝对局部坐标 cells、控制器、朝向等）。 */
public final class NormalizedMultiblock {
    public record Pos(int x, int y, int z) {}
    public record Cell(int x, int y, int z, char ch, String role, ContentDefs.Accept accept) {}

    public final ContentDefs.MultiBlockDef definition;
    public final String id;
    public final String name;
    public final int width, depth, height;
    public final Pos controller;
    public final List<Cell> cells;
    public final List<Integer> facings;
    public final List<String> controllerBlockIds;
    public final Map<String, Integer> minimums;
    public final Map<String, Integer> minBlockCounts;
    public final Map<String, Integer> roleCellCounts;

    public NormalizedMultiblock(ContentDefs.MultiBlockDef def, List<ContentDefs.BlockDef> allBlocks) {
        this.definition = def;
        this.id = def.id();
        this.name = def.name();
        if (def.pattern() == null || def.pattern().layers() == null || def.pattern().layers().isEmpty()) {
            throw new IllegalArgumentException("多方块 " + id + ": pattern.layers 必须非空");
        }
        List<List<String>> layers = def.pattern().layers();
        int d = layers.get(0).size();
        int w = layers.get(0).get(0).length();
        if (w < 1 || d < 1 || layers.size() > 64) throw new IllegalArgumentException("多方块 " + id + ": 尺寸非法");
        List<Cell> built = new ArrayList<>();
        Map<String, Integer> roleCounts = new LinkedHashMap<>();
        Pos ctrl = null;
        for (int z = 0; z < layers.size(); z++) {
            List<String> layer = layers.get(z);
            if (layer.size() != d) throw new IllegalArgumentException("多方块 " + id + ": 深度不一致");
            for (int y = 0; y < d; y++) {
                String row = layer.get(y);
                if (row.length() != w) throw new IllegalArgumentException("多方块 " + id + ": 宽度不一致");
                for (int x = 0; x < w; x++) {
                    char ch = row.charAt(x);
                    ContentDefs.Part part = def.parts().get(String.valueOf(ch));
                    if (part == null) throw new IllegalArgumentException("多方块 " + id + ": 模式字符未定义 " + ch);
                    built.add(new Cell(x, y, z, ch, part.role(), part.accept()));
                    roleCounts.merge(part.role(), 1, Integer::sum);
                    if ("controller".equals(part.role())) {
                        if (ctrl != null) throw new IllegalArgumentException("多方块 " + id + ": controller 必须恰好一个");
                        ctrl = new Pos(x, y, z);
                    }
                }
            }
        }
        if (ctrl == null) throw new IllegalArgumentException("多方块 " + id + ": 缺少 controller");
        this.width = w; this.depth = d; this.height = layers.size();
        this.controller = ctrl;
        this.cells = List.copyOf(built);
        this.roleCellCounts = Map.copyOf(roleCounts);
        this.minimums = def.minimums() == null ? Map.of() : Map.copyOf(def.minimums());
        this.minBlockCounts = def.minBlockCounts() == null ? Map.of() : Map.copyOf(def.minBlockCounts());
        this.facings = Boolean.FALSE.equals(def.rotatable()) ? List.of(0) : List.of(0, 1, 2, 3);
        List<String> ctrlIds = new ArrayList<>();
        for (ContentDefs.BlockDef b : allBlocks) {
            if (matchesAccept(b, def.parts().get(String.valueOf(built.stream().filter(c -> "controller".equals(c.role())).findFirst().orElseThrow().ch())).accept())) {
                ctrlIds.add(b.id());
            }
        }
        if (ctrlIds.isEmpty()) throw new IllegalArgumentException("多方块 " + id + ": controller 没有匹配方块");
        this.controllerBlockIds = List.copyOf(ctrlIds);
        for (var e : this.minimums.entrySet()) {
            int have = roleCounts.getOrDefault(e.getKey(), 0);
            if (e.getValue() < 0 || e.getValue() > have) throw new IllegalArgumentException("多方块 " + id + ": minimums 超界 " + e.getKey());
        }
        for (String bid : this.minBlockCounts.keySet()) {
            if (allBlocks.stream().noneMatch(b -> b.id().equals(bid))) throw new IllegalArgumentException("多方块 " + id + ": minBlockCounts 未知方块 " + bid);
        }
    }

    public static boolean matchesAccept(ContentDefs.BlockDef block, ContentDefs.Accept accept) {
        if (block == null || accept == null) return false;
        if (accept.blocks() != null && accept.blocks().contains(block.id())) return true;
        if (accept.tags() != null && block.tags() != null) {
            for (String tag : accept.tags()) if (block.tags().contains(tag)) return true;
        }
        return Boolean.TRUE.equals(accept.anySolid()) && block.solid();
    }

    public Set<String> functionalRoles() {
        Set<String> out = new LinkedHashSet<>(roleCellCounts.keySet());
        out.removeAll(Set.of("structure", "air", "controller"));
        return out;
    }
}

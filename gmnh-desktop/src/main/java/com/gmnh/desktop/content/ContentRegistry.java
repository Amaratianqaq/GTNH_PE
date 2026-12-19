package com.gmnh.desktop.content;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** GMNH 桌面版统一内容注册表：读资源 JSON，做引用校验，提供查询/搜索。 */
public final class ContentRegistry {
    public record Summary(int blocks, int items, int recipes, int multiblocks) {}

    private final Map<String, ContentDefs.BlockDef> blocks = new LinkedHashMap<>();
    private final Map<String, ContentDefs.ItemDef> items = new LinkedHashMap<>();
    private final Map<String, ContentDefs.RecipeDef> recipes = new LinkedHashMap<>();
    private final Map<String, NormalizedMultiblock> multiblocks = new LinkedHashMap<>();
    private final Map<String, String> blockToItemId = new LinkedHashMap<>();

    public ContentRegistry(
            List<ContentDefs.BlockDef> blockSeeds,
            List<ContentDefs.ItemDef> itemSeeds,
            List<ContentDefs.RecipeDef> recipeSeeds,
            List<ContentDefs.MultiBlockDef> multiblockSeeds
    ) {
        for (ContentDefs.BlockDef b : blockSeeds) putUnique(blocks, b.id(), b, "block");
        for (ContentDefs.ItemDef it : itemSeeds) putUnique(items, it.id(), it, "item");
        for (ContentDefs.RecipeDef r : recipeSeeds) putUnique(recipes, r.id(), r, "recipe");
        for (ContentDefs.BlockDef b : blocks.values()) {
            if (b.id().isBlank() || b.name() == null || b.name().isBlank()) throw new IllegalArgumentException("block id/name 缺失");
            if (b.color() == null || b.color().length < 3) throw new IllegalArgumentException("block " + b.id() + " color 非法");
        }
        for (ContentDefs.ItemDef it : items.values()) {
            if (it.stackSize() < 1 || it.stackSize() > 999) throw new IllegalArgumentException("item stackSize 非法: " + it.id());
            if (it.placeBlock() != null && !blocks.containsKey(it.placeBlock())) throw new IllegalArgumentException("item placeBlock 引用缺失: " + it.id());
            if (it.placeBlock() != null && blockToItemId.putIfAbsent(it.placeBlock(), it.id()) != null) throw new IllegalArgumentException("多个物品映射到同一方块: " + it.placeBlock());
        }
        for (ContentDefs.RecipeDef r : recipes.values()) {
            if (r.inputs() == null || r.inputs().isEmpty() || r.outputs() == null || r.outputs().isEmpty()) throw new IllegalArgumentException("recipe 输入输出为空: " + r.id());
            for (ContentDefs.RecipeRef ref : concat(r.inputs(), r.outputs())) {
                if (!items.containsKey(ref.item()) || ref.count() <= 0) throw new IllegalArgumentException("recipe 引用非法: " + r.id() + " -> " + ref.item());
            }
            if (r.station() == null || r.station().isBlank()) throw new IllegalArgumentException("recipe station 为空: " + r.id());
        }
        for (ContentDefs.MultiBlockDef m : multiblockSeeds) {
            NormalizedMultiblock nm = new NormalizedMultiblock(m, List.copyOf(blocks.values()));
            if (multiblocks.putIfAbsent(m.id(), nm) != null) throw new IllegalArgumentException("duplicate multiblock " + m.id());
            for (ContentDefs.Part p : m.parts().values()) {
                if (p.accept() != null && p.accept().blocks() != null) {
                    for (String bid : p.accept().blocks()) if (!blocks.containsKey(bid)) throw new IllegalArgumentException("multiblock block 引用缺失: " + m.id() + " -> " + bid);
                }
            }
        }
        for (ContentDefs.RecipeDef r : recipes.values()) {
            if (!r.station().equals("hand") && !r.station().equals("crafting_table") && !multiblocks.containsKey(r.station())) {
                throw new IllegalArgumentException("recipe station 未知: " + r.station());
            }
        }
        for (ContentDefs.MultiBlockDef m : multiblockSeeds) {
            for (String bid : m.minBlockCounts() == null ? List.<String>of() : m.minBlockCounts().keySet()) {
                if (!blocks.containsKey(bid)) throw new IllegalArgumentException("minBlockCounts 未知方块: " + bid);
            }
            for (String role : m.minimums() == null ? List.<String>of() : m.minimums().keySet()) {
                int have = multiblocks.get(m.id()).roleCellCounts.getOrDefault(role, 0);
                if (m.minimums().get(role) > have) throw new IllegalArgumentException("minimums 超出模式格数: " + m.id() + "." + role);
            }
        }
    }

    private static <T> void putUnique(Map<String, T> map, String id, T value, String kind) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException(kind + " id 空白");
        if (map.putIfAbsent(id, value) != null) throw new IllegalArgumentException("duplicate " + kind + " id: " + id);
    }
    private static <T> List<T> concat(List<T> a, List<T> b) {
        List<T> out = new ArrayList<>(a); out.addAll(b); return out;
    }
    public static ContentRegistry loadDefault() {
        ObjectMapper om = new ObjectMapper();
        try {
            List<ContentDefs.BlockDef> blocks = read(om, "content/blocks.json", new TypeReference<>() {});
            List<ContentDefs.ItemDef> items = read(om, "content/items.json", new TypeReference<>() {});
            List<ContentDefs.RecipeDef> recipes = read(om, "content/recipes.json", new TypeReference<>() {});
            List<ContentDefs.MultiBlockDef> multi = read(om, "content/multiblocks.json", new TypeReference<>() {});
            return new ContentRegistry(blocks, items, recipes, multi);
        } catch (IOException e) {
            throw new IllegalStateException("无法读取内置内容资源: " + e.getMessage(), e);
        }
    }
    private static <T> List<T> read(ObjectMapper om, String resource, TypeReference<List<T>> type) throws IOException {
        try (InputStream in = ContentRegistry.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) throw new IOException("missing classpath resource " + resource);
            return om.readValue(in, type);
        }
    }

    public List<ContentDefs.BlockDef> allBlocks() { return List.copyOf(blocks.values()); }
    public List<ContentDefs.ItemDef> allItems() { return List.copyOf(items.values()); }
    public List<ContentDefs.RecipeDef> allRecipes() { return List.copyOf(recipes.values()); }
    public List<NormalizedMultiblock> allMultiblocks() { return List.copyOf(multiblocks.values()); }
    public ContentDefs.BlockDef getBlock(String id) { return blocks.get(id); }
    public ContentDefs.ItemDef getItem(String id) { return items.get(id); }
    public ContentDefs.RecipeDef getRecipe(String id) { return recipes.get(id); }
    public NormalizedMultiblock getMultiblock(String id) { return multiblocks.get(id); }
    public String itemForBlock(String blockId) { return blockToItemId.get(blockId); }
    public boolean isSolid(String blockId) {
        ContentDefs.BlockDef b = blocks.get(blockId);
        return b != null && b.solid();
    }
    public Summary summary() { return new Summary(blocks.size(), items.size(), recipes.size(), multiblocks.size()); }

    public List<ContentDefs.BlockDef> searchBlocks(String query, String category, String tag, boolean excludeAir, int limit) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String cat = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        String tg = tag == null ? "" : tag.trim().toLowerCase(Locale.ROOT);
        String[] words = q.isEmpty() ? new String[0] : q.split("\\s+");
        List<ContentDefs.BlockDef> out = new ArrayList<>();
        for (ContentDefs.BlockDef b : blocks.values()) {
            if (excludeAir && "air".equals(b.id())) continue;
            if (!cat.isEmpty() && !cat.equalsIgnoreCase(b.category())) continue;
            if (!tg.isEmpty() && (b.tags() == null || b.tags().stream().noneMatch(t -> t.equalsIgnoreCase(tg)))) continue;
            String hay = (b.id() + " " + b.name() + " " + b.category() + " " + String.join(" ", b.tags() == null ? List.<String>of() : b.tags()) + " " + (b.description() == null ? "" : b.description())).toLowerCase(Locale.ROOT);
            boolean ok = true;
            for (String w : words) if (!hay.contains(w)) { ok = false; break; }
            if (ok) { out.add(b); if (out.size() >= (limit <= 0 ? 30 : limit)) break; }
        }
        return out;
    }
}

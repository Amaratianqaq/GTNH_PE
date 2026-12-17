package com.gearbound.core.world;

import java.util.Arrays;
import java.util.Optional;

/**
 * 首版世界瓦片。id 会写入 WorldState 的 tileOverrides 和 /api/world；颜色仅用于 Canvas 占位绘制。
 * resourceId/harvestActionId 非空时，后续地图采集把它映射到现有内容行动，而不是另起产出表。
 */
public enum WorldTile {
    GRASS("grass", "草地", "#4f7351", true, null, null),
    WATER("water", "水", "#2d5f82", false, null, null),
    SAND("sand", "沙地", "#b7a36c", true, "sand", "gather_sand"),
    GRAVEL("gravel", "沙砾地", "#858a8d", true, "gravel", "gather_gravel"),
    CLAY("clay", "黏土地", "#9a6b55", true, "clay", "gather_clay"),
    STONE("stone", "岩石", "#686e74", false, "stone", "gather_stone"),
    TREE("tree", "树木", "#315b3c", false, "wood", "gather_wood"),
    COPPER_OUTCROP("copper_outcrop", "铜矿露头", "#b87546", false, "copper_ore", "gather_copper"),
    TIN_OUTCROP("tin_outcrop", "锡矿露头", "#c2c4cd", false, "tin_ore", "gather_tin"),
    LAVA("lava", "熔岩", "#c7562b", false, "lava", "gather_lava");

    private final String id;
    private final String displayName;
    private final String color;
    private final boolean walkable;
    private final String resourceId;
    private final String harvestActionId;

    WorldTile(String id, String displayName, String color, boolean walkable,
              String resourceId, String harvestActionId) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.walkable = walkable;
        this.resourceId = resourceId;
        this.harvestActionId = harvestActionId;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String color() {
        return color;
    }

    public boolean walkable() {
        return walkable;
    }

    public String resourceId() {
        return resourceId;
    }

    public String harvestActionId() {
        return harvestActionId;
    }

    public static Optional<WorldTile> find(String id) {
        return Arrays.stream(values()).filter(tile -> tile.id.equals(id)).findFirst();
    }

    public static WorldTile byId(String id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("未知世界瓦片：" + id));
    }
}

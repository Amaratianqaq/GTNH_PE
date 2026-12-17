package com.gearbound.core.world;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * W1.2/W1.3：随 SaveGame 持久化的世界状态（与 GameState 兄弟字段，不进入 GameEngine）。
 * 未访问地形由 seed 推导；这里只保存玩家、访问过的区块和瓦片覆盖增量。
 */
public record WorldState(
        long seed,
        int playerX,
        int playerY,
        Set<String> visitedChunks,
        Map<String, String> tileOverrides,
        long worldTicks
) {

    public WorldState {
        Objects.requireNonNull(visitedChunks, "visitedChunks");
        Objects.requireNonNull(tileOverrides, "tileOverrides");
        visitedChunks = Collections.unmodifiableSet(new LinkedHashSet<>(visitedChunks));
        tileOverrides = Collections.unmodifiableMap(new LinkedHashMap<>(tileOverrides));
        if (worldTicks < 0) {
            throw new IllegalArgumentException("worldTicks 不能为负");
        }
    }

    public static WorldState newWorld(long seed) {
        return new WorldState(seed, WorldGeometry.SPAWN_X, WorldGeometry.SPAWN_Y,
                Set.of(WorldGeometry.chunkKeyAt(WorldGeometry.SPAWN_X, WorldGeometry.SPAWN_Y)),
                Map.of(), 0);
    }

    public static WorldState newDefaultWorld() {
        return newWorld(WorldGeometry.DEFAULT_SEED);
    }

    /** 返回覆盖后的瓦片；先查 tileOverrides，再落到纯函数生成器。 */
    public WorldTile tileAt(int x, int y) {
        if (!WorldGeometry.inBounds(x, y)) {
            throw new IllegalArgumentException("世界坐标越界：" + x + "," + y);
        }
        String override = tileOverrides.get(WorldGeometry.tileKey(x, y));
        return override != null ? WorldTile.byId(override) : WorldGenerator.tileAt(seed, x, y);
    }

    public WorldState withPlayer(int x, int y) {
        Set<String> visited = new LinkedHashSet<>(visitedChunks);
        visited.add(WorldGeometry.chunkKeyAt(x, y));
        return new WorldState(seed, x, y, visited, tileOverrides, worldTicks);
    }

    public WorldState withOverride(int x, int y, WorldTile tile) {
        Map<String, String> next = new LinkedHashMap<>(tileOverrides);
        next.put(WorldGeometry.tileKey(x, y), tile.id());
        return new WorldState(seed, playerX, playerY, visitedChunks, next, worldTicks);
    }
}

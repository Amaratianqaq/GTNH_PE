package com.gearbound.core.world;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 确定性 2D 世界生成：seed+坐标的纯函数；不存在共享随机状态。
 *
 * <p>出生区块 (2,2) 的局部 6..25 区域固定清成草地，并保底水、沙、黏土、沙砾、
 * 石、树、铜/锡露头、熔岩。出生区块以外沿 x=80/y=80 留一格确定性走廊，避免
 * 某个种子把离开出生区的路完全封死。出生区的固定覆盖不触及区块边界，因此
 * 相邻区块边界上的连续噪声不受影响。</p>
 */
public final class WorldGenerator {

    private static final int SPAWN_CHUNK_X = WorldGeometry.chunkX(WorldGeometry.SPAWN_X);
    private static final int SPAWN_CHUNK_Y = WorldGeometry.chunkY(WorldGeometry.SPAWN_Y);
    private static final int SPAWN_BASE_X = SPAWN_CHUNK_X * WorldGeometry.CHUNK_SIZE;
    private static final int SPAWN_BASE_Y = SPAWN_CHUNK_Y * WorldGeometry.CHUNK_SIZE;
    private static final int CLEAR_MIN = 6;
    private static final int CLEAR_MAX = 25;
    private static final Map<String, WorldTile> SPAWN_OVERRIDES = buildSpawnOverrides();

    private WorldGenerator() {
    }

    private static Map<String, WorldTile> buildSpawnOverrides() {
        Map<String, WorldTile> tiles = new java.util.LinkedHashMap<>();
        for (int ly = CLEAR_MIN; ly <= CLEAR_MAX; ly++) {
            for (int lx = CLEAR_MIN; lx <= CLEAR_MAX; lx++) {
                putLocal(tiles, lx, ly, WorldTile.GRASS);
            }
        }
        // 出生点北面的小水塘与沙岸（水面不可走，但清晰可见）。
        for (int x = 14; x <= 16; x++) {
            for (int y = 11; y <= 12; y++) {
                putLocal(tiles, x, y, WorldTile.WATER);
            }
        }
        for (int x = 13; x <= 17; x++) {
            putLocal(tiles, x, 13, WorldTile.SAND);
        }
        putLocal(tiles, 13, 11, WorldTile.SAND);
        putLocal(tiles, 13, 12, WorldTile.SAND);
        putLocal(tiles, 17, 11, WorldTile.SAND);
        putLocal(tiles, 17, 12, WorldTile.SAND);

        // 西侧沙砾、东侧黏土、南侧石簇；保证步行可达。
        putLocal(tiles, 10, 16, WorldTile.GRAVEL);
        putLocal(tiles, 11, 16, WorldTile.GRAVEL);
        putLocal(tiles, 10, 17, WorldTile.GRAVEL);
        putLocal(tiles, 22, 16, WorldTile.CLAY);
        putLocal(tiles, 22, 17, WorldTile.CLAY);
        putLocal(tiles, 23, 16, WorldTile.CLAY);
        putLocal(tiles, 16, 21, WorldTile.STONE);
        putLocal(tiles, 17, 21, WorldTile.STONE);
        putLocal(tiles, 16, 22, WorldTile.STONE);

        // 树、露头、熔岩都放在清空区内，有草格相邻可达。
        putLocal(tiles, 19, 15, WorldTile.TREE);
        putLocal(tiles, 10, 12, WorldTile.TREE);
        putLocal(tiles, 21, 10, WorldTile.TREE);
        putLocal(tiles, 16, 24, WorldTile.COPPER_OUTCROP);
        putLocal(tiles, 24, 20, WorldTile.TIN_OUTCROP);
        putLocal(tiles, 21, 23, WorldTile.LAVA);

        // 清空区内需要保留一小片草地给出生点（16,16）。
        putLocal(tiles, 16, 16, WorldTile.GRASS);
        return Map.copyOf(tiles);
    }

    private static void putLocal(Map<String, WorldTile> tiles, int lx, int ly, WorldTile tile) {
        tiles.put(WorldGeometry.tileKey(SPAWN_BASE_X + lx, SPAWN_BASE_Y + ly), tile);
    }

    /** 连续值噪声的高度/湿度（用于边界连续测试与瓦片分类）；范围约 0..1。 */
    public static double elevationAt(long seed, int x, int y) {
        return valueNoise(seed, (x + 0.5) / 16.0, (y + 0.5) / 16.0, 0x11L) * 0.68
                + valueNoise(seed, (x + 0.5) / 6.0, (y + 0.5) / 6.0, 0x23L) * 0.32;
    }

    public static double moistureAt(long seed, int x, int y) {
        return valueNoise(seed ^ 0x5DEECE66DL, (x + 0.5) / 18.0, (y + 0.5) / 18.0, 0x37L) * 0.7
                + valueNoise(seed ^ 0x5DEECE66DL, (x + 0.5) / 7.0, (y + 0.5) / 7.0, 0x41L) * 0.3;
    }

    public static WorldTile tileAt(long seed, int x, int y) {
        if (!WorldGeometry.inBounds(x, y)) {
            throw new IllegalArgumentException("世界坐标越界：" + x + "," + y);
        }
        String key = WorldGeometry.tileKey(x, y);
        WorldTile fixed = SPAWN_OVERRIDES.get(key);
        if (fixed != null) {
            return fixed;
        }
        // 确定性十字走廊：出生行/列从出生区延伸到其余区块，保证步行探索不会随机被封死。
        if ((x == WorldGeometry.SPAWN_X || y == WorldGeometry.SPAWN_Y)
                && (WorldGeometry.chunkX(x) != SPAWN_CHUNK_X || WorldGeometry.chunkY(y) != SPAWN_CHUNK_Y)) {
            return WorldTile.GRASS;
        }
        double elevation = elevationAt(seed, x, y);
        double moisture = moistureAt(seed, x, y);
        if (elevation < 0.34) {
            return WorldTile.WATER;
        }
        if (elevation < 0.42) {
            return WorldTile.SAND;
        }
        if (elevation > 0.72) {
            return WorldTile.STONE;
        }
        if (moisture > 0.67 && elevation < 0.66) {
            return WorldTile.TREE;
        }
        if (moisture < 0.24) {
            return WorldTile.GRAVEL;
        }
        if (moisture > 0.56 && elevation < 0.58) {
            return WorldTile.CLAY;
        }
        return WorldTile.GRASS;
    }

    /** 行优先的 32×32 瓦片 id 列表；长度始终为 CHUNK_SIZE²。 */
    public static List<String> chunkTileIds(long seed, int chunkX, int chunkY) {
        if (chunkX < 0 || chunkX >= WorldGeometry.CHUNKS_X
                || chunkY < 0 || chunkY >= WorldGeometry.CHUNKS_Y) {
            throw new IllegalArgumentException("区块越界：" + chunkX + ":" + chunkY);
        }
        List<String> ids = new ArrayList<>(WorldGeometry.CHUNK_SIZE * WorldGeometry.CHUNK_SIZE);
        int baseX = chunkX * WorldGeometry.CHUNK_SIZE;
        int baseY = chunkY * WorldGeometry.CHUNK_SIZE;
        for (int y = 0; y < WorldGeometry.CHUNK_SIZE; y++) {
            for (int x = 0; x < WorldGeometry.CHUNK_SIZE; x++) {
                ids.add(tileAt(seed, baseX + x, baseY + y).id());
            }
        }
        return List.copyOf(ids);
    }

    public static Map<WorldTile, Integer> countSpawnChunk(long seed) {
        Map<WorldTile, Integer> counts = new EnumMap<>(WorldTile.class);
        for (String id : chunkTileIds(seed, SPAWN_CHUNK_X, SPAWN_CHUNK_Y)) {
            counts.merge(WorldTile.byId(id), 1, Integer::sum);
        }
        return counts;
    }

    private static double valueNoise(long seed, double x, double y, long salt) {
        int x0 = floor(x);
        int y0 = floor(y);
        double tx = x - x0;
        double ty = y - y0;
        tx = tx * tx * (3.0 - 2.0 * tx);
        ty = ty * ty * (3.0 - 2.0 * ty);
        double a = random01(seed, x0, y0, salt);
        double b = random01(seed, x0 + 1, y0, salt);
        double c = random01(seed, x0, y0 + 1, salt);
        double d = random01(seed, x0 + 1, y0 + 1, salt);
        double top = a + (b - a) * tx;
        double bottom = c + (d - c) * tx;
        return top + (bottom - top) * ty;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static double random01(long seed, int x, int y, long salt) {
        long value = seed * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        value ^= (long) x * 0x94D049BB133111EBL + (long) y * 0xD6E8FEB86659FD93L;
        return (mix64(value) >>> 11) * 0x1.0p-53;
    }

    private static long mix64(long value) {
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        value *= 0xc4ceb9fe1a85ec53L;
        value ^= value >>> 33;
        return value;
    }
}

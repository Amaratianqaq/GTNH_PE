package com.gearbound.core.world;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** W1.2：世界几何、确定性生成、100 个种子出生保底与区块边界连续性。 */
class WorldGeneratorTest {

    private static final long DEFAULT_SEED = WorldGeometry.DEFAULT_SEED;

    @Test
    void geometryAndDefaultWorldMatchArchitecture() {
        assertEquals(32, WorldGeometry.TILE_PIXELS);
        assertEquals(32, WorldGeometry.CHUNK_SIZE);
        assertEquals(5, WorldGeometry.CHUNKS_X);
        assertEquals(5, WorldGeometry.CHUNKS_Y);
        assertEquals(160, WorldGeometry.WIDTH);
        assertEquals(160, WorldGeometry.HEIGHT);
        assertEquals(80, WorldGeometry.SPAWN_X);
        assertEquals(80, WorldGeometry.SPAWN_Y);
        assertEquals(20_261_217L, DEFAULT_SEED);

        WorldState world = WorldState.newDefaultWorld();
        assertEquals(DEFAULT_SEED, world.seed());
        assertEquals(80, world.playerX());
        assertEquals(80, world.playerY());
        assertEquals(Set.of("2:2"), world.visitedChunks());
        assertEquals(0, world.worldTicks());
        assertEquals(WorldTile.GRASS, world.tileAt(80, 80));
        assertTrue(world.tileAt(80, 80).walkable());
        assertTrue(WorldStateValidator.problems(world).isEmpty());
    }

    @Test
    void oneHundredSeedsGuaranteeWalkableSpawnResources() {
        EnumSet<WorldTile> required = EnumSet.of(WorldTile.WATER, WorldTile.SAND, WorldTile.CLAY,
                WorldTile.GRAVEL, WorldTile.STONE, WorldTile.TREE,
                WorldTile.COPPER_OUTCROP, WorldTile.TIN_OUTCROP, WorldTile.LAVA);
        for (int i = 0; i < 100; i++) {
            long seed = DEFAULT_SEED + i * 104_729L;
            List<String> ids = WorldGenerator.chunkTileIds(seed, 2, 2);
            assertEquals(32 * 32, ids.size());
            Map<WorldTile, Integer> counts = WorldGenerator.countSpawnChunk(seed);
            for (WorldTile tile : required) {
                assertTrue(counts.getOrDefault(tile, 0) > 0, "seed " + seed + " 缺少 " + tile.id());
            }
            assertTrue(counts.getOrDefault(WorldTile.GRASS, 0) > 200);
            assertTrue(reachableAdjacent(ids, WorldTile.GRASS, required),
                    "seed " + seed + " 的保底资源必须都能从出生点步行靠近");
        }
    }

    @Test
    void sameSeedSnapshotEqualsAndDifferentSeedDiffers() {
        List<String> first = WorldGenerator.chunkTileIds(DEFAULT_SEED, 0, 0);
        List<String> again = WorldGenerator.chunkTileIds(DEFAULT_SEED, 0, 0);
        assertEquals(first, again);
        List<String> different = WorldGenerator.chunkTileIds(DEFAULT_SEED + 1, 0, 0);
        assertNotEquals(first, different, "不同种子至少应在非保底区块产生不同快照");
        assertEquals(32 * 32, WorldGenerator.chunkTileIds(DEFAULT_SEED, 4, 4).size());
        assertThrows(IllegalArgumentException.class,
                () -> WorldGenerator.chunkTileIds(DEFAULT_SEED, 5, 0));
        assertThrows(IllegalArgumentException.class,
                () -> WorldGenerator.tileAt(DEFAULT_SEED, -1, 0));
    }

    @Test
    void adjacentChunkBoundaryFieldsAreContinuous() {
        double maxElevationStep = 0;
        double maxMoistureStep = 0;
        for (int boundary = 32; boundary < WorldGeometry.WIDTH; boundary += 32) {
            for (int y = 0; y < WorldGeometry.HEIGHT; y++) {
                maxElevationStep = Math.max(maxElevationStep,
                        Math.abs(WorldGenerator.elevationAt(DEFAULT_SEED, boundary - 1, y)
                                - WorldGenerator.elevationAt(DEFAULT_SEED, boundary, y)));
                maxMoistureStep = Math.max(maxMoistureStep,
                        Math.abs(WorldGenerator.moistureAt(DEFAULT_SEED, boundary - 1, y)
                                - WorldGenerator.moistureAt(DEFAULT_SEED, boundary, y)));
            }
        }
        for (int boundary = 32; boundary < WorldGeometry.HEIGHT; boundary += 32) {
            for (int x = 0; x < WorldGeometry.WIDTH; x++) {
                maxElevationStep = Math.max(maxElevationStep,
                        Math.abs(WorldGenerator.elevationAt(DEFAULT_SEED, x, boundary - 1)
                                - WorldGenerator.elevationAt(DEFAULT_SEED, x, boundary)));
                maxMoistureStep = Math.max(maxMoistureStep,
                        Math.abs(WorldGenerator.moistureAt(DEFAULT_SEED, x, boundary - 1)
                                - WorldGenerator.moistureAt(DEFAULT_SEED, x, boundary)));
            }
        }
        assertTrue(maxElevationStep < 0.12, "跨区块边界的单格高度跳变应平滑，实际=" + maxElevationStep);
        assertTrue(maxMoistureStep < 0.15, "跨区块边界的单格湿度跳变应平滑，实际=" + maxMoistureStep);
    }

    /** 出生点能走到每个保底资源至少一个相邻草格。 */
    private static boolean reachableAdjacent(List<String> ids, WorldTile walkable, EnumSet<WorldTile> required) {
        boolean[][] reached = new boolean[32][32];
        Deque<int[]> queue = new ArrayDeque<>();
        reached[16][16] = true;
        queue.add(new int[]{16, 16});
        while (!queue.isEmpty()) {
            int[] at = queue.remove();
            for (int[] d : List.of(new int[]{1, 0}, new int[]{-1, 0}, new int[]{0, 1}, new int[]{0, -1})) {
                int nx = at[0] + d[0];
                int ny = at[1] + d[1];
                if (nx < 0 || nx >= 32 || ny < 0 || ny >= 32 || reached[ny][nx]) {
                    continue;
                }
                WorldTile tile = WorldTile.byId(ids.get(ny * 32 + nx));
                if (tile.walkable()) {
                    reached[ny][nx] = true;
                    queue.add(new int[]{nx, ny});
                }
            }
        }
        EnumSet<WorldTile> seen = EnumSet.noneOf(WorldTile.class);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                if (!reached[y][x]) {
                    continue;
                }
                for (int[] d : List.of(new int[]{1, 0}, new int[]{-1, 0}, new int[]{0, 1}, new int[]{0, -1})) {
                    int nx = x + d[0];
                    int ny = y + d[1];
                    if (nx >= 0 && nx < 32 && ny >= 0 && ny < 32) {
                        seen.add(WorldTile.byId(ids.get(ny * 32 + nx)));
                    }
                }
            }
        }
        return seen.containsAll(required);
    }
}

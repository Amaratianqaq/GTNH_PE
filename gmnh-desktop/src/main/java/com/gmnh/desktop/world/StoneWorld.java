package com.gmnh.desktop.world;

import com.gmnh.desktop.content.ContentRegistry;

/**
 * 32×24×8 有限石世界（与网页纵切同种子/同初始数据）：z=0..3 石底，z=4 约18%凸柱，
 * 出生周围2格清空。方块网格是整数；玩家位置是 double 的脚底中心坐标，碰撞用 AABB。
 */
public final class StoneWorld {
    public static final int DEFAULT_WIDTH = 32;
    public static final int DEFAULT_DEPTH = 24;
    public static final int DEFAULT_HEIGHT = 8;
    public static final int DEFAULT_SEED = 20261219;
    public static final int BASE_Z = 4;
    public static final double PLAYER_HALF_WIDTH = 0.3;
    public static final double PLAYER_HEIGHT = 1.8;
    public static final double EYE_HEIGHT = 1.62;

    public record Volume(int size, String[] blocks, int originX, int originY, int originZ) {
        public String get(int x, int y, int z) {
            if (x < 0 || y < 0 || z < 0 || x >= size || y >= size || z >= size) return "air";
            return blocks[(z * size + y) * size + x];
        }
    }

    public final int width, depth, height, seed;
    public final int bumpClearRadius;
    public final double bumpChance;
    private final String[] blocks;
    public final ContentRegistry content;
    private int revision = 0;
    /** 脚底中心：x/y 可以在方块内部任意小数，z=脚底高度（站在方块顶面时为整数）。 */
    public double playerX, playerY, playerZ;

    public StoneWorld(ContentRegistry content) {
        this(content, DEFAULT_WIDTH, DEFAULT_DEPTH, DEFAULT_HEIGHT, DEFAULT_SEED, 0.18, 2);
    }
    public StoneWorld(ContentRegistry content, int width, int depth, int height, int seed, double bumpChance, int bumpClearRadius) {
        this.content = content;
        this.width = width; this.depth = depth; this.height = height; this.seed = seed;
        this.bumpChance = bumpChance; this.bumpClearRadius = bumpClearRadius;
        this.blocks = new String[width * depth * height];
        this.reset();
    }

    public int index(int x, int y, int z) { return (z * depth + y) * width + x; }
    public boolean inBounds(int x, int y, int z) { return x >= 0 && x < width && y >= 0 && y < depth && z >= 0 && z < height; }
    public String getBlock(int x, int y, int z) { return inBounds(x, y, z) ? blocks[index(x, y, z)] : null; }
    public boolean setBlock(int x, int y, int z, String id) {
        if (!inBounds(x, y, z)) return false;
        if (content.getBlock(id) == null) throw new IllegalArgumentException("未知方块: " + id);
        blocks[index(x, y, z)] = id;
        revision++;
        return true;
    }
    public int revision() { return revision; }

    private static double hash01(int x, int y, int seed) {
        int h = (x + 101) * 374761393 ^ (y + 211) * 668265263 ^ (seed + 17) * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return Integer.toUnsignedLong(h ^ (h >>> 16)) / 4294967296.0;
    }

    public int spawnTileX() { return width / 2; }
    public int spawnTileY() { return depth / 2; }
    public boolean bumpAt(int x, int y) {
        int px = (int) Math.floor(playerX), py = (int) Math.floor(playerY);
        if (Math.abs(x - px) <= bumpClearRadius && Math.abs(y - py) <= bumpClearRadius) return false;
        return hash01(x, y, seed) < bumpChance;
    }

    public StoneWorld reset() {
        java.util.Arrays.fill(blocks, "air");
        // 玩家脚底中心在中心格 (width/2, depth/2) 的方块中心上，站在 z=3 的石头顶面 → 脚底 z=4.0。
        playerX = spawnTileX() + 0.5; playerY = spawnTileY() + 0.5; playerZ = BASE_Z;
        for (int y = 0; y < depth; y++) for (int x = 0; x < width; x++) {
            for (int z = 0; z < BASE_Z && z < height; z++) setBlock(x, y, z, "stone");
            if (BASE_Z < height && bumpAt(x, y)) setBlock(x, y, BASE_Z, "stone");
        }
        return this;
    }

    public boolean isSolid(String id) { return content.isSolid(id); }
    public boolean isSolidAt(int x, int y, int z) { String id = getBlock(x, y, z); return id != null && isSolid(id); }
    public String blockAt(double x, double y, double z) {
        return getBlock((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }
    public boolean pointInSolid(double x, double y, double z) {
        String id = blockAt(x, y, z); return id != null && isSolid(id);
    }

    /** 玩家 AABB（0.6×0.6×1.8）在给定脚底中心位置是否与固体/世界边界相撞。 */
    public boolean collidesPlayerAt(double x, double y, double z) {
        double hw = PLAYER_HALF_WIDTH;
        double minX = x - hw, maxX = x + hw, minY = y - hw, maxY = y + hw, minZ = z, maxZ = z + PLAYER_HEIGHT;
        if (minX < 0 || minY < 0 || maxX > width || maxY > depth || minZ < 0) return true;
        int x0 = (int) Math.floor(minX + 1e-9), x1 = (int) Math.floor(maxX - 1e-9);
        int y0 = (int) Math.floor(minY + 1e-9), y1 = (int) Math.floor(maxY - 1e-9);
        int z0 = (int) Math.floor(minZ + 1e-9), z1 = (int) Math.floor(maxZ - 1e-9);
        for (int bz = z0; bz <= z1; bz++) for (int by = y0; by <= y1; by++) for (int bx = x0; bx <= x1; bx++) {
            if (isSolidAt(bx, by, bz)) return true;
        }
        return false;
    }
    public boolean playerIntersectsBlock(int bx, int by, int bz) {
        double hw = PLAYER_HALF_WIDTH;
        return playerX + hw > bx && playerX - hw < bx + 1
                && playerY + hw > by && playerY - hw < by + 1
                && playerZ + PLAYER_HEIGHT > bz && playerZ < bz + 1;
    }
    // 落地后连续物理可能把脚底留在 3.9999999996 这类数值边界；加极小 epsilon 归到正确所在格。
    public int tileX() { return (int) Math.floor(playerX + 1e-7); }
    public int tileY() { return (int) Math.floor(playerY + 1e-7); }
    public int tileZ() { return (int) Math.floor(playerZ + 1e-7); }
    public int countBlock(String id) {
        int n = 0; for (String b : blocks) if (id.equals(b)) n++; return n;
    }

    /**
     * 兼容旧 7³ 局部预览的读取（新主视图已改用 PerspectiveRenderer 直接读世界）。
     * 中心格为玩家脚底所在格，索引 [z][y][x]。
     */
    public Volume localCube(int radius) {
        int size = radius * 2 + 1;
        String[] out = new String[size * size * size];
        int tx = tileX(), ty = tileY(), tz = tileZ();
        for (int z = 0; z < size; z++) for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            String id = getBlock(tx - radius + x, ty - radius + y, tz - radius + z);
            out[(z * size + y) * size + x] = id == null ? "air" : id;
        }
        return new Volume(size, out, tx - radius, ty - radius, tz - radius);
    }
}

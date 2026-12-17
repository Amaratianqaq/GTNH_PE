package com.gearbound.core.world;

/**
 * W1.1 钉住的有限世界几何：32×32 区块，5×5 区块，tile 32 逻辑像素。
 */
public final class WorldGeometry {

    public static final int TILE_PIXELS = 32;
    public static final int CHUNK_SIZE = 32;
    public static final int CHUNKS_X = 5;
    public static final int CHUNKS_Y = 5;
    public static final int WIDTH = CHUNK_SIZE * CHUNKS_X;
    public static final int HEIGHT = CHUNK_SIZE * CHUNKS_Y;
    public static final int SPAWN_X = 80;
    public static final int SPAWN_Y = 80;
    public static final long DEFAULT_SEED = 20_261_217L;

    private WorldGeometry() {
    }

    public static int chunkX(int x) {
        return x / CHUNK_SIZE;
    }

    public static int chunkY(int y) {
        return y / CHUNK_SIZE;
    }

    public static String chunkKey(int chunkX, int chunkY) {
        return chunkX + ":" + chunkY;
    }

    public static String chunkKeyAt(int x, int y) {
        return chunkKey(chunkX(x), chunkY(y));
    }

    public static String tileKey(int x, int y) {
        return x + "," + y;
    }

    public static boolean inBounds(int x, int y) {
        return x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT;
    }
}

package com.gearbound.core.world;

import com.gearbound.core.save.SaveValidationException;

import java.util.ArrayList;
import java.util.List;

/**
 * 世界状态的结构校验（W1.3）：与卡片 SaveStateValidator 分开，不改变 GameState 校验。
 */
public final class WorldStateValidator {

    private WorldStateValidator() {
    }

    public static List<String> problems(WorldState world) {
        List<String> problems = new ArrayList<>();
        if (world == null) {
            problems.add("世界状态不能为空");
            return problems;
        }
        if (!WorldGeometry.inBounds(world.playerX(), world.playerY())) {
            problems.add("玩家坐标越界：" + world.playerX() + "," + world.playerY());
        }
        for (String key : world.visitedChunks()) {
            String[] parts = key == null ? new String[0] : key.split(":", -1);
            if (parts.length != 2) {
                problems.add("访问区块键格式错误：" + key);
                continue;
            }
            try {
                int cx = Integer.parseInt(parts[0]);
                int cy = Integer.parseInt(parts[1]);
                if (cx < 0 || cx >= WorldGeometry.CHUNKS_X || cy < 0 || cy >= WorldGeometry.CHUNKS_Y) {
                    problems.add("访问区块越界：" + key);
                }
            } catch (NumberFormatException error) {
                problems.add("访问区块键格式错误：" + key);
            }
        }
        for (var entry : world.tileOverrides().entrySet()) {
            String key = entry.getKey();
            String[] parts = key == null ? new String[0] : key.split(",", -1);
            try {
                if (parts.length != 2) {
                    throw new NumberFormatException("shape");
                }
                int x = Integer.parseInt(parts[0]);
                int y = Integer.parseInt(parts[1]);
                if (!WorldGeometry.inBounds(x, y)) {
                    problems.add("瓦片覆盖坐标越界：" + key);
                }
            } catch (NumberFormatException error) {
                problems.add("瓦片覆盖坐标格式错误：" + key);
            }
            if (entry.getValue() == null || WorldTile.find(entry.getValue()).isEmpty()) {
                problems.add("瓦片覆盖引用了未知瓦片：" + entry.getKey() + " -> " + entry.getValue());
            }
        }
        if (world.worldTicks() < 0) {
            problems.add("worldTicks 不能为负");
        }
        return problems;
    }

    public static void validate(WorldState world) {
        List<String> problems = problems(world);
        if (!problems.isEmpty()) {
            throw new SaveValidationException(problems);
        }
    }
}

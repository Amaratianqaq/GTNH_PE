package com.gmnh.desktop.content;

import com.gmnh.desktop.world.StoneWorld;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 石窑等多方块的 4 向检查、全图扫描与开发用 stamp（移植自 gameplay-slice/tables.js）。 */
public final class MultiblockEngine {
    private MultiblockEngine() {}

    public record Failure(String kind, String detail) {}
    public record CheckResult(
            boolean ok,
            String definitionId,
            String name,
            int facing,
            NormalizedMultiblock.Pos controllerPos,
            Map<String, Integer> counts,
            Map<String, Integer> blockCounts,
            int structureCount,
            int matchedCells,
            List<Failure> failures
    ) {}

    public static int[] rotate(int dx, int dy, int facing) {
        int f = ((facing % 4) + 4) % 4;
        return switch (f) {
            case 0 -> new int[]{dx, dy};
            case 1 -> new int[]{-dy, dx};
            case 2 -> new int[]{-dx, -dy};
            default -> new int[]{dy, -dx};
        };
    }

    public static CheckResult check(ContentRegistry registry, StoneWorld world, NormalizedMultiblock def, NormalizedMultiblock.Pos ctrl, int facing) {
        int f = ((facing % 4) + 4) % 4;
        List<Failure> failures = new ArrayList<>();
        if (!def.facings.contains(f)) failures.add(new Failure("facing-not-allowed", "朝向 " + f + " 不允许"));
        String ctrlBlock = world.getBlock(ctrl.x(), ctrl.y(), ctrl.z());
        if (!def.controllerBlockIds.contains(ctrlBlock)) failures.add(new Failure("controller-block", "控制器位置是 " + ctrlBlock));
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, Integer> blockCounts = new LinkedHashMap<>();
        for (NormalizedMultiblock.Cell cell : def.cells) {
            int[] r = rotate(cell.x() - def.controller.x(), cell.y() - def.controller.y(), f);
            int wx = ctrl.x() + r[0], wy = ctrl.y() + r[1], wz = ctrl.z() + (cell.z() - def.controller.z());
            String actual = world.getBlock(wx, wy, wz);
            if (!NormalizedMultiblock.matchesAccept(registry.getBlock(actual), cell.accept())) {
                failures.add(new Failure("block-mismatch", "(" + wx + "," + wy + "," + wz + ") 期望 " + cell.role() + "，实际 " + actual));
                continue;
            }
            counts.merge(cell.role(), 1, Integer::sum);
            blockCounts.merge(actual, 1, Integer::sum);
        }
        for (var e : def.minimums.entrySet()) {
            int actual = counts.getOrDefault(e.getKey(), 0);
            if (actual < e.getValue()) failures.add(new Failure("role-minimum", e.getKey() + " 需要≥" + e.getValue() + "，实际 " + actual));
        }
        for (var e : def.minBlockCounts.entrySet()) {
            int actual = blockCounts.getOrDefault(e.getKey(), 0);
            if (actual < e.getValue()) failures.add(new Failure("block-minimum", e.getKey() + " 需要≥" + e.getValue() + "，实际 " + actual));
        }
        int matched = counts.values().stream().mapToInt(Integer::intValue).sum();
        return new CheckResult(failures.isEmpty(), def.id, def.name, f, ctrl, Map.copyOf(counts), Map.copyOf(blockCounts), counts.getOrDefault("structure", 0), matched, List.copyOf(failures));
    }

    public static List<CheckResult> scan(ContentRegistry registry, StoneWorld world) {
        List<CheckResult> found = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (NormalizedMultiblock def : registry.allMultiblocks()) {
            for (int z = 0; z < world.height; z++) for (int y = 0; y < world.depth; y++) for (int x = 0; x < world.width; x++) {
                if (!def.controllerBlockIds.contains(world.getBlock(x, y, z))) continue;
                for (int facing : def.facings) {
                    CheckResult result = check(registry, world, def, new NormalizedMultiblock.Pos(x, y, z), facing);
                    if (!result.ok()) continue;
                    String key = def.id + "@" + x + "," + y + "," + z;
                    if (seen.add(key)) found.add(result);
                    break;
                }
            }
        }
        return found;
    }

    /** 开发/验收辅助：按模式盖章（structure→stone，其它取 accept 的首个方块）。 */
    public static CheckResult stamp(ContentRegistry registry, StoneWorld world, NormalizedMultiblock def, NormalizedMultiblock.Pos ctrl, int facing) {
        int f = ((facing % 4) + 4) % 4;
        for (NormalizedMultiblock.Cell cell : def.cells) {
            int[] r = rotate(cell.x() - def.controller.x(), cell.y() - def.controller.y(), f);
            int wx = ctrl.x() + r[0], wy = ctrl.y() + r[1], wz = ctrl.z() + (cell.z() - def.controller.z());
            String block;
            if ("air".equals(cell.role())) block = "air";
            else if ("structure".equals(cell.role())) block = "stone";
            else if (cell.accept() != null && cell.accept().blocks() != null && !cell.accept().blocks().isEmpty()) block = cell.accept().blocks().get(0);
            else if (cell.accept() != null && cell.accept().tags() != null && !cell.accept().tags().isEmpty()) {
                block = registry.allBlocks().stream().filter(b -> cell.accept().tags().stream().anyMatch(t -> b.tags() != null && b.tags().contains(t)) && NormalizedMultiblock.matchesAccept(b, cell.accept())).map(ContentDefs.BlockDef::id).findFirst().orElse("stone");
            } else block = "stone";
            world.setBlock(wx, wy, wz, block);
        }
        return check(registry, world, def, ctrl, f);
    }
}

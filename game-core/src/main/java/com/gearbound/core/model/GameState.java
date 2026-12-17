package com.gearbound.core.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 可完整序列化的玩家状态。它不包含服务器时间；时间只通过 advance(state, elapsedMillis) 进入。
 */
public record GameState(
        String ageId,
        String activeActionId,
        long actionProgressMillis,
        Map<String, Long> resources,
        Map<String, Long> lifetimeProduced,
        List<MachineState> machines,
        Set<String> claimedMilestones,
        String activeCraftingId,
        long craftingProgressMillis,
        Map<String, Long> toolDurability,
        Set<String> claimedQuests
) {

    /**
     * 库存和累计产出使用带饱和的 long，避免长时间挂机时溢出为负数。
     */
    public static final long MAX_STOCK = 9_000_000_000_000_000L;

    public GameState {
        Objects.requireNonNull(ageId, "ageId");
        if (actionProgressMillis < 0) {
            throw new IllegalArgumentException("actionProgressMillis 不能为负");
        }
        if (activeActionId == null && actionProgressMillis != 0) {
            throw new IllegalArgumentException("没有进行中的行动时，行动进度必须为 0");
        }
        if (craftingProgressMillis < 0) {
            throw new IllegalArgumentException("craftingProgressMillis 不能为负");
        }
        if (activeCraftingId == null && craftingProgressMillis != 0) {
            throw new IllegalArgumentException("没有进行中的制作时，制作进度必须为 0");
        }
        resources = orderedNonNegative(resources, "resources");
        lifetimeProduced = orderedNonNegative(lifetimeProduced, "lifetimeProduced");
        machines = List.copyOf(Objects.requireNonNull(machines, "machines"));
        claimedMilestones = Collections.unmodifiableSet(
                new LinkedHashSet<>(Objects.requireNonNull(claimedMilestones, "claimedMilestones")));
        toolDurability = orderedNonNegative(toolDurability, "toolDurability");
        claimedQuests = Collections.unmodifiableSet(
                new LinkedHashSet<>(Objects.requireNonNull(claimedQuests, "claimedQuests")));
    }

    public static GameState initial(String ageId) {
        return new GameState(ageId, null, 0, Map.of(), Map.of(), List.of(), Set.of(), null, 0, Map.of(), Set.of());
    }

    private static Map<String, Long> orderedNonNegative(Map<String, Long> source, String field) {
        Objects.requireNonNull(source, field);
        Map<String, Long> copy = new LinkedHashMap<>();
        source.forEach((id, amount) -> {
            if (amount == null || amount < 0 || amount > MAX_STOCK) {
                throw new IllegalArgumentException(field + " 中 " + id + " 的数量越界：" + amount);
            }
            copy.put(id, amount);
        });
        return Collections.unmodifiableMap(copy);
    }
}

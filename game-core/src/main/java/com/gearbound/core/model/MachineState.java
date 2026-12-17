package com.gearbound.core.model;

import java.util.Objects;

/**
 * 一台已建成设备的运行状态。active 表示本周期原料已扣除、正在等待完成。
 * 暂停时保留 active 与 progress，恢复后继续，不额外扣料。
 */
public record MachineState(
        String id,
        String buildingId,
        String recipeId,
        boolean enabled,
        boolean active,
        long progressMillis
) {

    public MachineState {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(buildingId, "buildingId");
        if (progressMillis < 0) {
            throw new IllegalArgumentException("progressMillis 不能为负");
        }
    }
}

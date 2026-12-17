package com.gearbound.server.api;

import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 动态状态。玩家指令成功后都返回同一结构，前端只需要一条 applyState 路径。
 */
public record StateResponse(
        String ageId,
        String activeActionId,
        long actionProgressMillis,
        String activeCraftingId,
        long craftingProgressMillis,
        Map<String, Long> toolDurability,
        Map<String, Long> resources,
        Map<String, Long> lifetimeProduced,
        List<MachineState> machines,
        Set<String> claimedMilestones,
        Set<String> claimedQuests,
        long serverTimeEpochMillis,
        long lastSimulatedAtEpochMillis,
        OfflineReportResponse offlineReport
) {

    public static StateResponse from(GameState state, long serverTime, long lastSimulatedAt,
                                     OfflineReportResponse offlineReport) {
        return new StateResponse(
                state.ageId(),
                state.activeActionId(),
                state.actionProgressMillis(),
                state.activeCraftingId(),
                state.craftingProgressMillis(),
                state.toolDurability(),
                state.resources(),
                state.lifetimeProduced(),
                state.machines(),
                state.claimedMilestones(),
                state.claimedQuests(),
                serverTime,
                lastSimulatedAt,
                offlineReport
        );
    }
}

package com.gearbound.server.persistence;

import com.gearbound.core.model.MachineState;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * schemaVersion=2 的磁盘信封形状。它比当前状态少 claimedQuests；
 * 只用于读入旧档并迁移，不再用于向外写出。
 */
final class LegacySaveV2 {

    private LegacySaveV2() {
    }

    public record SaveGame(
            int schemaVersion,
            String contentVersion,
            long savedAtEpochMillis,
            State state
    ) {
    }

    public record State(
            String ageId,
            String activeActionId,
            long actionProgressMillis,
            Map<String, Long> resources,
            Map<String, Long> lifetimeProduced,
            List<MachineState> machines,
            Set<String> claimedMilestones,
            String activeCraftingId,
            long craftingProgressMillis,
            Map<String, Long> toolDurability
    ) {
    }
}

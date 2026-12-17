package com.gearbound.server.persistence;

import com.gearbound.core.model.MachineState;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * schemaVersion=1 的磁盘信封形状。只用于把旧档读入并迁移，不再用于向外写出。
 */
final class LegacySaveV1 {

    private LegacySaveV1() {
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
            Set<String> claimedMilestones
    ) {
    }
}

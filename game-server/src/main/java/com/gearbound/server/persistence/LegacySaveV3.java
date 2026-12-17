package com.gearbound.server.persistence;

import com.gearbound.core.model.GameState;

/**
 * schemaVersion=3 的信封：含 claimedQuests，但还没有世界字段。
 * 只用于读入旧档；fromV3 给它补确定性默认世界并写回 v4。
 */
final class LegacySaveV3 {

    private LegacySaveV3() {
    }

    public record SaveGame(
            int schemaVersion,
            String contentVersion,
            long savedAtEpochMillis,
            GameState state
    ) {
    }
}

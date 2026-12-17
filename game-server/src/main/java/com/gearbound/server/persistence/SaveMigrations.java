package com.gearbound.server.persistence;

import com.gearbound.core.model.GameState;
import com.gearbound.core.world.WorldState;

import java.util.Map;
import java.util.Set;

/**
 * 显式存档迁移。JsonFileSaveRepository 先把旧信封读成 LegacySaveV1，再调用这里生成当前 schema。
 */
final class SaveMigrations {

    private SaveMigrations() {
    }

    static SaveGame fromV1(LegacySaveV1.SaveGame legacy) {
        if (legacy == null) {
            throw new SaveLoadException("v1 存档信封为空");
        }
        if (legacy.schemaVersion() != 1) {
            throw new SaveLoadException("不是 schemaVersion=1 的存档：" + legacy.schemaVersion());
        }
        LegacySaveV1.State state = legacy.state();
        if (state == null) {
            throw new SaveLoadException("v1 存档缺少 state");
        }
        GameState migrated = new GameState(
                state.ageId(),
                state.activeActionId(),
                state.actionProgressMillis(),
                state.resources(),
                state.lifetimeProduced(),
                state.machines(),
                state.claimedMilestones(),
                null,
                0,
                Map.of(),
                Set.of()
        );
        return new SaveGame(
                SaveGame.CURRENT_SCHEMA_VERSION,
                legacy.contentVersion(),
                legacy.savedAtEpochMillis(),
                migrated,
                WorldState.newDefaultWorld()
        );
    }

    static SaveGame fromV2(LegacySaveV2.SaveGame legacy) {
        if (legacy == null) {
            throw new SaveLoadException("v2 存档信封为空");
        }
        if (legacy.schemaVersion() != 2) {
            throw new SaveLoadException("不是 schemaVersion=2 的存档：" + legacy.schemaVersion());
        }
        LegacySaveV2.State state = legacy.state();
        if (state == null) {
            throw new SaveLoadException("v2 存档缺少 state");
        }
        GameState migrated = new GameState(
                state.ageId(),
                state.activeActionId(),
                state.actionProgressMillis(),
                state.resources(),
                state.lifetimeProduced(),
                state.machines(),
                state.claimedMilestones(),
                state.activeCraftingId(),
                state.craftingProgressMillis(),
                state.toolDurability(),
                Set.of()
        );
        return new SaveGame(
                SaveGame.CURRENT_SCHEMA_VERSION,
                legacy.contentVersion(),
                legacy.savedAtEpochMillis(),
                migrated,
                WorldState.newDefaultWorld()
        );
    }

    static SaveGame fromV3(LegacySaveV3.SaveGame legacy) {
        if (legacy == null) {
            throw new SaveLoadException("v3 存档信封为空");
        }
        if (legacy.schemaVersion() != 3) {
            throw new SaveLoadException("不是 schemaVersion=3 的存档：" + legacy.schemaVersion());
        }
        if (legacy.state() == null) {
            throw new SaveLoadException("v3 存档缺少 state");
        }
        return new SaveGame(
                SaveGame.CURRENT_SCHEMA_VERSION,
                legacy.contentVersion(),
                legacy.savedAtEpochMillis(),
                legacy.state(),
                WorldState.newDefaultWorld()
        );
    }
}

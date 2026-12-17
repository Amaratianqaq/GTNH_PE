package com.gearbound.server.persistence;

import com.gearbound.core.model.GameState;

import java.util.Objects;

/**
 * 磁盘存档的最外层信封。schemaVersion 变化时应先迁移，再交给当前引擎读取。
 */
public record SaveGame(
        int schemaVersion,
        String contentVersion,
        long savedAtEpochMillis,
        GameState state
) {

    public static final int CURRENT_SCHEMA_VERSION = 2;

    public SaveGame {
        Objects.requireNonNull(state, "state");
        if (savedAtEpochMillis < 0) {
            throw new IllegalArgumentException("savedAtEpochMillis 不能为负");
        }
    }
}

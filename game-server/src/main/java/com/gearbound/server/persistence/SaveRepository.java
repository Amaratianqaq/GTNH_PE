package com.gearbound.server.persistence;

import java.util.Optional;

/**
 * 存档出口。当前只有 JSON 文件实现，以后可替换为 SQLite 或云端存储。
 */
public interface SaveRepository {

    Optional<SaveGame> load();

    void save(SaveGame save);

    /**
     * 读取或校验失败时调用：把坏档改名保留，不静默覆盖玩家原始文件。
     */
    void quarantineCorruptSave();
}

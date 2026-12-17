package com.gearbound.server.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gearbound.server.config.GameProperties;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * 单存档 JSON 文件仓库：临时文件写完再原子替换，并保留一份上一个成功版本的 .bak。
 */
@Repository
public class JsonFileSaveRepository implements SaveRepository {

    private final ObjectMapper objectMapper;
    private final Path savePath;
    private final Path backupPath;

    public JsonFileSaveRepository(ObjectMapper objectMapper, GameProperties properties) {
        this.objectMapper = objectMapper;
        this.savePath = Path.of(properties.savePath()).toAbsolutePath().normalize();
        this.backupPath = savePath.resolveSibling(savePath.getFileName() + ".bak");
    }

    @Override
    public Optional<SaveGame> load() {
        if (!Files.exists(savePath)) {
            return Optional.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(savePath.toFile());
            if (root == null || !root.isObject()) {
                throw new SaveLoadException("存档根节点不是 JSON 对象");
            }
            int version = root.path("schemaVersion").asInt(-1);
            SaveGame save;
            if (version == 1) {
                LegacySaveV1.SaveGame legacy = objectMapper.treeToValue(root, LegacySaveV1.SaveGame.class);
                save = SaveMigrations.fromV1(legacy);
            } else if (version == 2) {
                LegacySaveV2.SaveGame legacy = objectMapper.treeToValue(root, LegacySaveV2.SaveGame.class);
                save = SaveMigrations.fromV2(legacy);
            } else if (version == 3) {
                LegacySaveV3.SaveGame legacy = objectMapper.treeToValue(root, LegacySaveV3.SaveGame.class);
                save = SaveMigrations.fromV3(legacy);
            } else if (version == SaveGame.CURRENT_SCHEMA_VERSION) {
                save = objectMapper.treeToValue(root, SaveGame.class);
            } else {
                throw new SaveLoadException("不支持的存档 schemaVersion="
                        + (version < 0 ? "缺失" : version)
                        + "，支持 1 到 " + SaveGame.CURRENT_SCHEMA_VERSION);
            }
            return Optional.ofNullable(save);
        } catch (SaveLoadException error) {
            throw error;
        } catch (Exception error) {
            throw new SaveLoadException("无法解析存档文件 " + savePath + "：" + error.getMessage(), error);
        }
    }

    @Override
    public void save(SaveGame save) {
        Path temporary = savePath.resolveSibling(savePath.getFileName() + ".tmp");
        try {
            Files.createDirectories(savePath.getParent());
            byte[] json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(save);
            Files.write(temporary, json);
            if (Files.exists(savePath)) {
                Files.copy(savePath, backupPath, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(temporary, savePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, savePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            throw new SavePersistenceException("保存存档失败 " + savePath + "：" + error.getMessage(), error);
        }
    }

    @Override
    public void quarantineCorruptSave() {
        if (!Files.exists(savePath)) {
            return;
        }
        String baseName = "save.corrupt-" + System.currentTimeMillis();
        Path target = savePath.resolveSibling(baseName + ".json");
        int suffix = 1;
        while (Files.exists(target)) {
            target = savePath.resolveSibling(baseName + "-" + suffix++ + ".json");
        }
        try {
            Files.move(savePath, target);
        } catch (IOException error) {
            throw new SavePersistenceException("隔离坏档失败 " + savePath + "：" + error.getMessage(), error);
        }
    }

    public Path savePath() {
        return savePath;
    }
}

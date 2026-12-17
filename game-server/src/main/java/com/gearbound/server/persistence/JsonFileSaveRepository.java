package com.gearbound.server.persistence;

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
            SaveGame save = objectMapper.readValue(savePath.toFile(), SaveGame.class);
            return Optional.ofNullable(save);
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

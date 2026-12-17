package com.gearbound.server.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.server.config.GameProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaveMigrationTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void v1SaveIsReadAsCurrentSchemaWithEmptyCraftingAndToolState() throws IOException {
        Path savePath = tempDir.resolve("data").resolve("save.json");
        Files.createDirectories(savePath.getParent());
        LegacySaveV1.SaveGame legacy = new LegacySaveV1.SaveGame(
                1,
                "steam-age/1",
                1_700_000_000_000L,
                new LegacySaveV1.State(
                        "frontier",
                        "gather_wood",
                        1_500,
                        Map.of("wood", 7L),
                        Map.of("wood", 10L),
                        List.of(),
                        Set.of()
                )
        );
        objectMapper.writeValue(savePath.toFile(), legacy);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        SaveGame loaded = repository.load().orElseThrow();

        assertEquals(SaveGame.CURRENT_SCHEMA_VERSION, loaded.schemaVersion());
        assertEquals("steam-age/1", loaded.contentVersion());
        assertEquals(1_700_000_000_000L, loaded.savedAtEpochMillis());
        assertEquals("frontier", loaded.state().ageId());
        assertEquals("gather_wood", loaded.state().activeActionId());
        assertEquals(1_500, loaded.state().actionProgressMillis());
        assertEquals(7L, loaded.state().resources().get("wood"));
        assertEquals(10L, loaded.state().lifetimeProduced().get("wood"));
        assertNull(loaded.state().activeCraftingId());
        assertEquals(0, loaded.state().craftingProgressMillis());
        assertTrue(loaded.state().toolDurability().isEmpty());
        assertDoesNotThrow(() -> SaveStateValidator.validate(loaded.state(), ContentCatalog.steamAge()));

        repository.save(loaded);
        SaveGame roundTrip = repository.load().orElseThrow();
        assertEquals(loaded, roundTrip);
        assertEquals(2, roundTrip.schemaVersion());
    }

    @Test
    void unsupportedSchemaVersionsAreRejected() throws IOException {
        Path savePath = tempDir.resolve("future-save.json");
        Files.writeString(savePath,
                "{\"schemaVersion\":99,\"contentVersion\":\"future\",\"savedAtEpochMillis\":1,\"state\":{}}");
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        SaveLoadException error = assertThrows(SaveLoadException.class, repository::load);
        assertTrue(error.getMessage().contains("不支持的存档 schemaVersion=99"));
    }

    @Test
    void v2SaveWithToolDurabilityRoundTripsWithoutLosingFields() throws IOException {
        Path savePath = tempDir.resolve("tools-save.json");
        GameState state = new GameState(
                "frontier",
                "gather_wood",
                500,
                Map.of("wood", 3L),
                Map.of("wood", 5L),
                List.of(),
                Set.of(),
                null,
                0,
                Map.of("flint_axe", 1L)
        );
        SaveGame save = new SaveGame(2, "steam-age/1", 1_700_000_000_000L, state);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        repository.save(save);
        SaveGame loaded = repository.load().orElseThrow();

        assertEquals(save, loaded);
        assertEquals(1L, loaded.state().toolDurability().get("flint_axe"));
        assertEquals(500, loaded.state().actionProgressMillis());
    }
}

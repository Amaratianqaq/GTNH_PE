package com.gearbound.server.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.world.WorldGeometry;
import com.gearbound.core.world.WorldState;
import com.gearbound.core.world.WorldStateValidator;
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
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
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
        assertEquals(SaveGame.CURRENT_SCHEMA_VERSION, roundTrip.schemaVersion());
    }

    @Test
    void unsupportedSchemaVersionsAreRejected() throws IOException {
        Path savePath = tempDir.resolve("future-save.json");
        Files.writeString(savePath,
                "{\"schemaVersion\":99,\"contentVersion\":\"future\",\"savedAtEpochMillis\":1,\"state\":{}}");
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        SaveLoadException error = assertThrows(SaveLoadException.class, repository::load);
        assertTrue(error.getMessage().contains("不支持的存档 schemaVersion=99"));
    }

    @Test
    void currentSaveWithToolDurabilityAndClaimedQuestRoundTripsWithoutLosingFields() throws IOException {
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
                Map.of("flint_axe", 1L),
                Set.of("q_first_wood")
        );
        SaveGame save = new SaveGame(SaveGame.CURRENT_SCHEMA_VERSION, "steam-age/1", 1_700_000_000_000L, state);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        repository.save(save);
        SaveGame loaded = repository.load().orElseThrow();

        assertEquals(save, loaded);
        assertEquals(1L, loaded.state().toolDurability().get("flint_axe"));
        assertEquals(Set.of("q_first_wood"), loaded.state().claimedQuests());
        assertEquals(500, loaded.state().actionProgressMillis());
    }

    @Test
    void v2SaveIsMigratedToCurrentSchemaWithEmptyClaimedQuests() throws IOException {
        Path savePath = tempDir.resolve("legacy-v2.json");
        LegacySaveV2.SaveGame legacy = new LegacySaveV2.SaveGame(
                2,
                "steam-age/1",
                1_700_000_000_000L,
                new LegacySaveV2.State(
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
                )
        );
        objectMapper.writeValue(savePath.toFile(), legacy);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        SaveGame loaded = repository.load().orElseThrow();

        assertEquals(SaveGame.CURRENT_SCHEMA_VERSION, loaded.schemaVersion());
        assertEquals("frontier", loaded.state().ageId());
        assertEquals("gather_wood", loaded.state().activeActionId());
        assertEquals(500, loaded.state().actionProgressMillis());
        assertEquals(3L, loaded.state().resources().get("wood"));
        assertEquals(1L, loaded.state().toolDurability().get("flint_axe"));
        assertTrue(loaded.state().claimedQuests().isEmpty());
        assertDoesNotThrow(() -> SaveStateValidator.validate(loaded.state(), ContentCatalog.steamAge()));

        repository.save(loaded);
        assertEquals(loaded, repository.load().orElseThrow());
        assertEquals(SaveGame.CURRENT_SCHEMA_VERSION, repository.load().orElseThrow().schemaVersion());
    }

    @Test
    void v1SaveWithLegacyLinesAndClaimedBronzeMilestoneStillLoadsAndValidates() throws IOException {
        Path savePath = tempDir.resolve("legacy-lines-v1.json");
        List<MachineState> legacyMachines = List.of(
                new MachineState("kiln#1", "kiln", "charcoal", false, false, 0),
                new MachineState("smelter#1", "smelter", "smelt_copper", false, false, 0),
                new MachineState("workshop#1", "workshop", "bronze_plate", false, false, 0)
        );
        LegacySaveV1.SaveGame legacy = new LegacySaveV1.SaveGame(
                1,
                "steam-age/1",
                1_700_000_000_000L,
                new LegacySaveV1.State(
                        "bronze",
                        null,
                        0,
                        Map.of("bronze_ingot", 3L),
                        Map.of("bronze_ingot", 10L),
                        legacyMachines,
                        Set.of("bronze_age")
                )
        );
        objectMapper.writeValue(savePath.toFile(), legacy);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        SaveGame loaded = repository.load().orElseThrow();

        assertEquals("bronze", loaded.state().ageId());
        assertEquals(3, loaded.state().machines().size());
        assertEquals("kiln#1", loaded.state().machines().getFirst().id());
        assertTrue(loaded.state().claimedMilestones().contains("bronze_age"));
        assertDoesNotThrow(() -> SaveStateValidator.validate(loaded.state(), ContentCatalog.steamAge()));

        repository.save(loaded);
        assertEquals(loaded, repository.load().orElseThrow());
    }

    @Test
    void v3SaveIsMigratedToV4WithDefaultDeterministicWorld() throws IOException {
        Path savePath = tempDir.resolve("legacy-v3.json");
        GameState state = new GameState(
                "frontier", "gather_wood", 500,
                Map.of("wood", 3L), Map.of("wood", 5L),
                List.of(), Set.of(), null, 0, Map.of(), Set.of("q_first_wood"));
        LegacySaveV3.SaveGame legacy = new LegacySaveV3.SaveGame(
                3, "steam-age/1", 1_700_000_000_000L, state);
        objectMapper.writeValue(savePath.toFile(), legacy);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        SaveGame loaded = repository.load().orElseThrow();

        assertEquals(SaveGame.CURRENT_SCHEMA_VERSION, loaded.schemaVersion());
        assertEquals(state, loaded.state());
        assertEquals(WorldState.newDefaultWorld(), loaded.world());
        assertEquals(WorldGeometry.DEFAULT_SEED, loaded.world().seed());
        assertEquals(Set.of("2:2"), loaded.world().visitedChunks());
        assertDoesNotThrow(() -> SaveStateValidator.validate(loaded.state(), ContentCatalog.steamAge()));
        assertDoesNotThrow(() -> WorldStateValidator.validate(loaded.world()));
        repository.save(loaded);
        assertEquals(loaded, repository.load().orElseThrow());
    }

    @Test
    void v4WorldStateWithPlayerVisitsAndTileOverridesRoundTrips() throws IOException {
        Path savePath = tempDir.resolve("world-v4.json");
        WorldState world = new WorldState(99L, 81, 80, Set.of("2:2"),
                Map.of("74,80", "grass", "80,80", "grass"), 1_200L);
        SaveGame save = new SaveGame(SaveGame.CURRENT_SCHEMA_VERSION, "steam-age/1",
                1_700_000_000_000L, GameState.initial("frontier"), world);
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);

        repository.save(save);
        SaveGame loaded = repository.load().orElseThrow();

        assertEquals(save, loaded);
        assertEquals(world, loaded.world());
        assertEquals(81, loaded.world().playerX());
        assertEquals("grass", loaded.world().tileOverrides().get("74,80"));
        assertEquals(1_200L, loaded.world().worldTicks());
        assertDoesNotThrow(() -> WorldStateValidator.validate(loaded.world()));
    }
}

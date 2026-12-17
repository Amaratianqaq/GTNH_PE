package com.gearbound.server.game;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.engine.GameEngine;
import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;
import com.gearbound.server.api.StateResponse;
import com.gearbound.server.config.GameProperties;
import com.gearbound.server.persistence.JsonFileSaveRepository;
import com.gearbound.server.persistence.SaveGame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameServiceTest {

    private static final long START = 1_700_000_000_000L;
    private static final long HOUR = 3_600_000L;

    @TempDir
    Path tempDir;

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void selectedActionIsPersistedAndReloaded() {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        fixture.service.initialize();
        fixture.service.selectAction("gather_wood");

        clock.advance(6_500);
        StateResponse live = fixture.service.state();
        assertEquals(2L, live.resources().get("wood"));
        assertEquals(500, live.actionProgressMillis());
        assertNull(live.offlineReport());

        fixture.service.autosave();
        fixture.service.shutdown();
        assertTrue(Files.exists(fixture.repository.savePath()));
        assertTrue(Files.exists(fixture.repository.savePath().resolveSibling("save.json.bak")));

        GameService restarted = new GameService(catalog, engine, fixture.repository,
                fixture.properties, clock);
        restarted.initialize();
        StateResponse loaded = restarted.state();
        assertEquals("gather_wood", loaded.activeActionId());
        assertEquals(2L, loaded.resources().get("wood"));
        assertEquals(500, loaded.actionProgressMillis());
        assertNull(loaded.offlineReport());
        restarted.shutdown();
    }

    @Test
    void offLineGapIsCreditedReportedCappedAndAcknowledged() {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        fixture.service.initialize();
        fixture.service.selectAction("gather_wood");

        clock.advance(10 * 60_000L);
        StateResponse tenMinutes = fixture.service.state();
        assertNotNull(tenMinutes.offlineReport());
        assertFalse(tenMinutes.offlineReport().capped());
        assertEquals(600_000, tenMinutes.offlineReport().awayMillis());
        assertEquals(600_000, tenMinutes.offlineReport().creditedMillis());
        assertEquals(0, tenMinutes.offlineReport().skippedMillis());
        assertEquals(200L, tenMinutes.offlineReport().gains().get("wood"));
        assertEquals(200L, tenMinutes.resources().get("wood"));
        assertEquals(0, tenMinutes.actionProgressMillis());
        assertEquals(clock.millis(), tenMinutes.lastSimulatedAtEpochMillis());

        StateResponse acknowledged = fixture.service.ackOfflineReport();
        assertNull(acknowledged.offlineReport());

        clock.advance(10 * HOUR);
        StateResponse longGap = fixture.service.state();
        assertNotNull(longGap.offlineReport());
        assertTrue(longGap.offlineReport().capped());
        assertEquals(10 * HOUR, longGap.offlineReport().awayMillis());
        assertEquals(8 * HOUR, longGap.offlineReport().creditedMillis());
        assertEquals(2 * HOUR, longGap.offlineReport().skippedMillis());
        assertEquals(9_600L, longGap.offlineReport().gains().get("wood"));
        assertEquals(9_800L, longGap.resources().get("wood"));

        fixture.service.autosave();
        SaveGame saved = fixture.repository.load().orElseThrow();
        assertEquals(clock.millis(), saved.savedAtEpochMillis());
        assertEquals(9_800L, saved.state().resources().get("wood"));

        GameService restarted = new GameService(catalog, engine, fixture.repository,
                fixture.properties, clock);
        restarted.initialize();
        StateResponse afterRestart = restarted.state();
        assertEquals(9_800L, afterRestart.resources().get("wood"));
        assertNull(afterRestart.offlineReport());
        restarted.shutdown();
    }

    @Test
    void restartAfterLongDowntimeCreditsEightHoursAtTheMost() {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        fixture.service.initialize();
        fixture.service.selectAction("gather_wood");
        clock.advance(10_000);
        StateResponse beforeShutdown = fixture.service.state();
        assertEquals(3L, beforeShutdown.resources().get("wood"));
        assertEquals(1_000, beforeShutdown.actionProgressMillis());
        fixture.service.shutdown();

        clock.advance(20 * HOUR);
        GameService restarted = new GameService(catalog, engine, fixture.repository,
                fixture.properties, clock);
        restarted.initialize();
        StateResponse state = restarted.state();

        assertEquals("gather_wood", state.activeActionId());
        assertEquals(9_603L, state.resources().get("wood"));
        assertEquals(1_000, state.actionProgressMillis());
        assertNotNull(state.offlineReport());
        assertTrue(state.offlineReport().capped());
        assertEquals(20 * HOUR, state.offlineReport().awayMillis());
        assertEquals(8 * HOUR, state.offlineReport().creditedMillis());
        assertEquals(12 * HOUR, state.offlineReport().skippedMillis());
        assertEquals(9_600L, state.offlineReport().gains().get("wood"));
        restarted.shutdown();
    }

    @Test
    void scheduledAutosaveDoesNotAdvanceTheSimulation() {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        fixture.service.initialize();
        fixture.service.selectAction("gather_wood");

        clock.advance(5_000);
        fixture.service.autosave();
        SaveGame saved = fixture.repository.load().orElseThrow();
        assertEquals(START, saved.savedAtEpochMillis());
        assertTrue(saved.state().resources().isEmpty());

        clock.advance(1_000);
        StateResponse state = fixture.service.state();
        assertEquals(2L, state.resources().get("wood"));
        assertEquals(0, state.actionProgressMillis());
    }

    @Test
    void anIdleNewGameDoesNotShowAnEmptyOfflineReport() {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        fixture.service.initialize();

        clock.advance(10 * 60_000L);
        StateResponse state = fixture.service.state();

        assertNull(state.offlineReport());
        assertTrue(state.resources().isEmpty());
        fixture.service.shutdown();
    }

    @Test
    void legacyV1SaveIsMigratedOnStartupInsteadOfBeingQuarantined() throws IOException {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        Path savePath = fixture.repository.savePath();
        Files.createDirectories(savePath.getParent());
        Map<String, Object> legacyState = new LinkedHashMap<>();
        legacyState.put("ageId", "frontier");
        legacyState.put("activeActionId", "gather_wood");
        legacyState.put("actionProgressMillis", 1_000);
        legacyState.put("resources", Map.of("wood", 2L));
        legacyState.put("lifetimeProduced", Map.of("wood", 3L));
        legacyState.put("machines", List.of());
        legacyState.put("claimedMilestones", Set.of());
        Map<String, Object> legacySave = new LinkedHashMap<>();
        legacySave.put("schemaVersion", 1);
        legacySave.put("contentVersion", "steam-age/1");
        legacySave.put("savedAtEpochMillis", START);
        legacySave.put("state", legacyState);
        objectMapper.writeValue(savePath.toFile(), legacySave);

        fixture.service.initialize();
        StateResponse state = fixture.service.state();

        assertEquals("gather_wood", state.activeActionId());
        assertEquals(1_000, state.actionProgressMillis());
        assertEquals(2L, state.resources().get("wood"));
        assertNull(state.activeCraftingId());
        assertEquals(0, state.craftingProgressMillis());
        assertTrue(state.toolDurability().isEmpty());
        assertNull(state.offlineReport());
        SaveGame rewritten = fixture.repository.load().orElseThrow();
        assertEquals(SaveGame.CURRENT_SCHEMA_VERSION, rewritten.schemaVersion());
        assertTrue(Files.exists(fixture.repository.savePath()), "迁移后应写回正常存档");
        fixture.service.shutdown();
    }

    @Test
    void offlineCraftingOfAToolAppearsInTheReportAndToolState() {
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);
        GameState prepared = new GameState(
                "frontier",
                null,
                0,
                Map.of("planks", 2L, "sticks", 2L),
                Map.of("planks", 2L, "sticks", 2L),
                List.of(new MachineState("workbench#1", "workbench", null, true, false, 0)),
                Set.of(),
                "wood_axe",
                0,
                Map.of(),
                Set.of()
        );
        fixture.repository.save(new SaveGame(
                SaveGame.CURRENT_SCHEMA_VERSION, catalog.contentVersion(), START, prepared));
        clock.advance(HOUR);

        fixture.service.initialize();
        StateResponse state = fixture.service.state();

        assertEquals(30L, state.toolDurability().get("wood_axe"));
        assertEquals(0L, state.resources().getOrDefault("planks", 0L));
        assertEquals(0L, state.resources().getOrDefault("sticks", 0L));
        assertNotNull(state.offlineReport());
        assertEquals(1L, state.offlineReport().gains().get("wood_axe"));
        assertEquals("wood_axe", state.activeCraftingId());
        fixture.service.shutdown();
    }

    @Test
    void corruptSaveIsQuarantinedInsteadOfSilentlyOverwritten() throws IOException {
        Path savePath = tempDir.resolve("data").resolve("save.json");
        Files.createDirectories(savePath.getParent());
        Files.writeString(savePath, "{ this is not valid json");
        MutableClock clock = new MutableClock(START);
        Fixture fixture = fixture(clock);

        fixture.service.initialize();

        assertTrue(Files.exists(savePath), "新游戏应写出可用存档");
        try (var files = Files.list(savePath.getParent())) {
            List<Path> quarantined = files.filter(path -> path.getFileName().toString().startsWith("save.corrupt-")).toList();
            assertEquals(1, quarantined.size());
            assertEquals("{ this is not valid json", Files.readString(quarantined.getFirst()));
        }
        StateResponse fresh = fixture.service.state();
        assertEquals("frontier", fresh.ageId());
        assertTrue(fresh.resources().isEmpty());
        fixture.service.shutdown();
    }

    private Fixture fixture(MutableClock clock) {
        Path savePath = tempDir.resolve("data").resolve("save.json");
        GameProperties properties = new GameProperties(savePath.toString(), 1_000, 28_800, 30, 15_000, 550);
        JsonFileSaveRepository repository = new JsonFileSaveRepository(objectMapper, properties);
        GameService service = new GameService(catalog, engine, repository, properties, clock);
        return new Fixture(service, repository, properties);
    }

    private record Fixture(GameService service, JsonFileSaveRepository repository, GameProperties properties) {
    }

    private static final class MutableClock extends Clock {

        private long millis;

        private MutableClock(long millis) {
            this.millis = millis;
        }

        void advance(long delta) {
            millis += delta;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }
    }
}

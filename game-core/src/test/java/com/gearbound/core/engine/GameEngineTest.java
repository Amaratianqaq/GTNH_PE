package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.model.MachineState;
import com.gearbound.core.save.SaveStateValidator;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameEngineTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    @Test
    void newGameStartsAtFrontierWithoutItemsOrProgress() {
        GameState state = engine.newState();

        assertEquals("frontier", state.ageId());
        assertNull(state.activeActionId());
        assertEquals(0, state.actionProgressMillis());
        assertTrue(state.resources().isEmpty());
        assertTrue(state.lifetimeProduced().isEmpty());
        assertTrue(state.machines().isEmpty());
        assertTrue(state.claimedMilestones().isEmpty());
        assertDoesNotThrow(() -> SaveStateValidator.validate(state, catalog));
    }

    @Test
    void selectedActionProgressesWhileAwayAndSwitchingResetsProgress() {
        GameState state = engine.selectAction(engine.newState(), "gather_wood");

        AdvanceOutcome first = engine.advance(state, 9_000);
        assertEquals(3L, first.state().resources().get("wood"));
        assertEquals(Map.of("wood", 3L), first.gains());
        assertEquals(0, first.state().actionProgressMillis());

        AdvanceOutcome partial = engine.advance(first.state(), 1_500);
        assertEquals(1_500, partial.state().actionProgressMillis());
        assertEquals(3L, partial.state().resources().get("wood"));
        assertSame(partial.state(), engine.selectAction(partial.state(), "gather_wood"));

        GameState switched = engine.selectAction(partial.state(), "gather_stone");
        assertEquals("gather_stone", switched.activeActionId());
        assertEquals(0, switched.actionProgressMillis());
        assertEquals(3L, switched.resources().get("wood"));

        AdvanceOutcome stone = engine.advance(switched, 2_000);
        assertEquals(0, stone.state().resources().getOrDefault("stone", 0L));
        assertEquals(2_000, stone.state().actionProgressMillis());

        GameCommandException locked = assertThrows(GameCommandException.class,
                () -> engine.selectAction(stone.state(), "gather_iron"));
        assertEquals(GameCommandException.Code.LOCKED, locked.code());
    }

    @Test
    void machineConsumesOnStartAndWaitsWhenStarved() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 10, "stone", 20);
        state = engine.build(state, "kiln");

        assertEquals("kiln#1", state.machines().getFirst().id());
        assertEquals("charcoal", state.machines().getFirst().recipeId());
        assertEquals(2L, state.resources().get("wood"));
        assertEquals(8L, state.resources().get("stone"));

        AdvanceOutcome started = engine.advance(state, 3_000);
        MachineState running = started.state().machines().getFirst();
        assertTrue(running.active());
        assertEquals(3_000, running.progressMillis());
        assertEquals(0, started.state().resources().getOrDefault("wood", 0L));
        assertTrue(started.gains().isEmpty());

        AdvanceOutcome finished = engine.advance(started.state(), 1_000);
        MachineState waiting = finished.state().machines().getFirst();
        assertFalse(waiting.active());
        assertEquals(0, waiting.progressMillis());
        assertEquals(1L, finished.state().resources().get("charcoal"));
        assertEquals(1L, finished.state().lifetimeProduced().get("charcoal"));
        assertEquals(Map.of("charcoal", 1L), finished.gains());

        AdvanceOutcome stillWaiting = engine.advance(finished.state(), 60_000);
        assertEquals(finished.state(), stillWaiting.state());
        assertTrue(stillWaiting.gains().isEmpty());
    }

    @Test
    void pausingKeepsTheReservedInputsAndResumesWhereItStopped() {
        GameState state = TestGameStates.stock(engine.newState(), "wood", 10, "stone", 20);
        state = engine.build(state, "kiln");
        state = engine.advance(state, 1_000).state();
        state = engine.setMachineEnabled(state, "kiln#1", false);

        AdvanceOutcome paused = engine.advance(state, 20_000);
        MachineState machine = paused.state().machines().getFirst();
        assertFalse(machine.enabled());
        assertTrue(machine.active());
        assertEquals(1_000, machine.progressMillis());
        assertFalse(paused.state().resources().containsKey("charcoal"));
        assertTrue(paused.gains().isEmpty());

        GameState resumed = engine.setMachineEnabled(paused.state(), "kiln#1", true);
        AdvanceOutcome done = engine.advance(resumed, 3_000);
        assertEquals(1L, done.state().resources().get("charcoal"));
        assertFalse(done.state().machines().getFirst().active());
        assertTrue(done.state().machines().getFirst().enabled());
        assertFalse(done.state().resources().containsKey("wood"));
    }

    @Test
    void changingRecipeDropsTheCurrentCycleButKeepsTheMachineEnabled() {
        GameState state = TestGameStates.stock(engine.newState(),
                "stone", 100, "wood", 100, "charcoal", 20, "copper_ore", 20, "tin_ore", 20);
        state = engine.build(state, "smelter");
        assertEquals("smelt_copper", state.machines().getFirst().recipeId());

        state = engine.advance(state, 2_000).state();
        assertEquals(18L, state.resources().get("copper_ore"));
        assertEquals(15L, state.resources().get("charcoal"));

        GameState changed = engine.setMachineRecipe(state, "smelter#1", "smelt_tin");
        MachineState machine = changed.machines().getFirst();
        assertEquals("smelt_tin", machine.recipeId());
        assertTrue(machine.enabled());
        assertFalse(machine.active());
        assertEquals(0, machine.progressMillis());
        assertEquals(18L, changed.resources().get("copper_ore"));

        AdvanceOutcome done = engine.advance(changed, 6_000);
        assertEquals(1L, done.state().resources().get("tin_ingot"));
        assertEquals(14L, done.state().resources().get("charcoal"));

        GameCommandException wrongBuilding = assertThrows(GameCommandException.class,
                () -> engine.setMachineRecipe(done.state(), "smelter#1", "bronze_plate"));
        assertEquals(GameCommandException.Code.NOT_FOUND, wrongBuilding.code());
    }

    @Test
    void buildingChecksCostUnlockAndInstanceLimit() {
        GameCommandException poor = assertThrows(GameCommandException.class,
                () -> engine.build(engine.newState(), "kiln"));
        assertEquals(GameCommandException.Code.INSUFFICIENT_RESOURCES, poor.code());

        GameState state = TestGameStates.stock(engine.newState(), "wood", 100, "stone", 100);
        state = engine.build(state, "kiln");
        state = engine.build(state, "kiln");
        assertEquals(84L, state.resources().get("wood"));
        assertEquals(76L, state.resources().get("stone"));
        assertEquals(2, state.machines().size());
        GameState full = state;

        GameCommandException limit = assertThrows(GameCommandException.class,
                () -> engine.build(full, "kiln"));
        assertEquals(GameCommandException.Code.LIMIT_REACHED, limit.code());

        GameCommandException locked = assertThrows(GameCommandException.class,
                () -> engine.build(full, "steam_boiler"));
        assertEquals(GameCommandException.Code.LOCKED, locked.code());
    }

    @Test
    void oneLargeAdvanceAndManySmallAdvancesReachTheSameState() {
        GameState state = TestGameStates.stock(engine.newState(),
                "wood", 200, "stone", 200, "charcoal", 50,
                "copper_ore", 50, "tin_ore", 50, "iron_ore", 100);
        state = engine.build(state, "kiln");
        state = engine.build(state, "smelter");
        state = engine.build(state, "water_well");
        state = engine.selectAction(state, "gather_wood");

        AdvanceOutcome oneShot = engine.advance(state, 600_000);
        GameState chunked = state;
        Map<String, Long> chunkedGains = new LinkedHashMap<>();
        for (int i = 0; i < 600; i++) {
            AdvanceOutcome step = engine.advance(chunked, 1_000);
            chunked = step.state();
            step.gains().forEach((id, amount) -> chunkedGains.merge(id, amount, Long::sum));
        }

        assertEquals(oneShot.state(), chunked);
        assertEquals(oneShot.gains(), chunkedGains);
        assertTrue(oneShot.state().resources().getOrDefault("charcoal", 0L) > 0);
        GameState finalChunked = chunked;
        assertDoesNotThrow(() -> SaveStateValidator.validate(finalChunked, catalog));
    }

    @Test
    void bronzeMilestoneUnlocksIronAndLaterRecipes() {
        GameState rich = TestGameStates.stock(engine.newState(),
                "bronze_ingot", 40, "stone", 100, "wood", 100,
                "bronze_plate", 20, "bronze_gear", 20, "bronze_pipe", 20,
                "charcoal", 20, "copper_ore", 20, "tin_ore", 20, "iron_ore", 20,
                "brick", 8, "fire_brick", 4, "copper_ingot", 2);
        GameState state = engine.build(rich, "workshop");
        state = engine.build(state, "smeltery");
        GameState beforeBronze = state;

        GameCommandException lockedSteam = assertThrows(GameCommandException.class,
                () -> engine.claimMilestone(beforeBronze, "steam_age"));
        assertEquals(GameCommandException.Code.LOCKED, lockedSteam.code());

        GameState bronze = engine.claimMilestone(beforeBronze, "bronze_age");
        assertEquals("bronze", bronze.ageId());
        assertTrue(bronze.claimedMilestones().contains("bronze_age"));
        assertFalse(engine.availableRecipes(beforeBronze, "smelter").stream().anyMatch(r -> r.id().equals("smelt_iron")));
        assertTrue(engine.availableRecipes(bronze, "smelter").stream().anyMatch(r -> r.id().equals("smelt_iron")));
        assertDoesNotThrow(() -> engine.selectAction(bronze, "gather_iron"));
        GameState withBoiler = engine.build(bronze, "steam_boiler");

        GameCommandException already = assertThrows(GameCommandException.class,
                () -> engine.claimMilestone(bronze, "bronze_age"));
        assertEquals(GameCommandException.Code.ALREADY_CLAIMED, already.code());
        assertDoesNotThrow(() -> SaveStateValidator.validate(withBoiler, catalog));
    }

    @Test
    void steamMilestoneOpensSteamCoreRecipeAndFinalMilestone() {
        GameState rich = TestGameStates.stock(engine.newState(),
                "bronze_ingot", 100, "bronze_plate", 100, "bronze_gear", 100, "bronze_pipe", 100,
                "iron_plate", 100, "iron_ingot", 100, "steam", 100,
                "stone", 100, "wood", 100, "charcoal", 100, "water", 100, "iron_ore", 100,
                "copper_ore", 100, "tin_ore", 100, "copper_ingot", 100, "tin_ingot", 100);
        GameState state = engine.build(TestGameStates.withAge(rich, "bronze"), "steam_forge");
        GameState withoutEngine = state;

        GameCommandException notReady = assertThrows(GameCommandException.class,
                () -> engine.claimMilestone(withoutEngine, "steam_age"));
        assertEquals(GameCommandException.Code.NOT_READY, notReady.code());

        state = engine.build(state, "steam_engine");
        assertFalse(engine.availableRecipes(state, "steam_forge").stream()
                .anyMatch(r -> r.id().equals("steam_core")));

        GameState steam = engine.claimMilestone(state, "steam_age");
        assertEquals("steam", steam.ageId());
        assertTrue(engine.availableRecipes(steam, "steam_forge").stream()
                .anyMatch(r -> r.id().equals("steam_core")));

        GameState forging = engine.setMachineRecipe(steam, "steam_forge#1", "steam_core");
        AdvanceOutcome done = engine.advance(forging, 8_000);
        assertEquals(1L, done.state().lifetimeProduced().get("steam_core"));

        GameState finished = engine.claimMilestone(done.state(), "first_steam_core");
        assertEquals("steam", finished.ageId());
        assertTrue(finished.claimedMilestones().contains("first_steam_core"));
        assertDoesNotThrow(() -> SaveStateValidator.validate(finished, catalog));
    }

    @Test
    void hugeStockSaturatesInsteadOfOverflowing() {
        long almostFull = GameState.MAX_STOCK - 1;
        GameState state = TestGameStates.stock(engine.newState(), "wood", almostFull);
        state = engine.selectAction(state, "gather_wood");

        AdvanceOutcome outcome = engine.advance(state, 6_000);

        assertEquals(GameState.MAX_STOCK, outcome.state().resources().get("wood"));
        assertEquals(GameState.MAX_STOCK, outcome.state().lifetimeProduced().get("wood"));
        assertEquals(2L, outcome.gains().get("wood"));
        assertTrue(outcome.state().resources().get("wood") > 0);
    }
}

package com.gearbound.core.engine;

import com.gearbound.core.content.ContentCatalog;
import com.gearbound.core.model.GameState;
import com.gearbound.core.testsupport.TestGameStates;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S1.5 炉火、研钵与土层材料：熔炉用木材作燃料，研钵提高燧石产率，
 * 砖与焦炉砖可以从空新档按确定路线烧出来。
 */
class FireAndSoilTest {

    private final ContentCatalog catalog = ContentCatalog.steamAge();
    private final GameEngine engine = new GameEngine(catalog);

    private GameState advance(GameState state, long millis) {
        return engine.advance(state, millis).state();
    }

    @Test
    void furnaceWaitsWithoutWoodThenSmeltsCopperAndTinWithWoodFuel() {
        GameState state = TestGameStates.stock(engine.newState(), "stone", 8, "clay", 3);
        state = engine.build(state, "furnace");
        assertEquals(1L, engine.countBuildings(state, "furnace"));
        assertEquals("furnace_copper", state.machines().getFirst().recipeId());
        assertEquals(List.of("furnace_copper", "furnace_tin", "furnace_brick", "furnace_fire_brick"),
                engine.availableRecipes(state, "furnace").stream().map(recipe -> recipe.id()).toList());

        state = TestGameStates.stock(state, "copper_ore", 2);
        AdvanceOutcome starved = engine.advance(state, 5_000);
        assertTrue(starved.gains().isEmpty());
        assertEquals(2L, starved.state().resources().get("copper_ore"));
        assertFalse(starved.state().machines().getFirst().active());
        assertEquals(0, starved.state().machines().getFirst().progressMillis());

        GameState fueled = TestGameStates.stock(starved.state(), "wood", 1);
        AdvanceOutcome copper = engine.advance(fueled, 5_000);
        assertEquals(1L, copper.gains().get("copper_ingot"));
        assertEquals(0L, copper.state().resources().getOrDefault("copper_ore", 0L));
        assertEquals(0L, copper.state().resources().getOrDefault("wood", 0L));

        GameState tinState = TestGameStates.stock(copper.state(), "tin_ore", 2, "wood", 1);
        tinState = engine.setMachineRecipe(tinState, "furnace#1", "furnace_tin");
        AdvanceOutcome tin = engine.advance(tinState, 5_000);
        assertEquals(1L, tin.gains().get("tin_ingot"));
        assertEquals(0L, tin.state().resources().getOrDefault("tin_ore", 0L));
        assertEquals(0L, tin.state().resources().getOrDefault("wood", 0L));
    }

    @Test
    void mortarUsesTwoGravelPerFlintComparedWithThreeForHandKnapping() {
        GameState hand = TestGameStates.stock(engine.newState(), "gravel", 6);
        hand = engine.selectCrafting(hand, "knap_flint");
        AdvanceOutcome handOutcome = engine.advance(hand, 2_400);
        assertEquals(2L, handOutcome.gains().get("flint"));
        assertEquals(0L, handOutcome.state().resources().getOrDefault("gravel", 0L));

        GameState grinding = TestGameStates.stock(engine.newState(),
                "gravel", 6, "stone", 2, "flint", 1);
        grinding = engine.build(grinding, "mortar");
        assertEquals("grind_flint", grinding.machines().getFirst().recipeId());
        assertEquals(0L, grinding.resources().getOrDefault("flint", 0L));
        AdvanceOutcome mortarOutcome = engine.advance(grinding, 4_500);

        assertEquals(3L, mortarOutcome.gains().get("flint"));
        assertEquals(3L, mortarOutcome.state().resources().get("flint"));
        assertEquals(0L, mortarOutcome.state().resources().getOrDefault("gravel", 0L));
        assertFalse(mortarOutcome.state().machines().getFirst().active());
        assertEquals(0, mortarOutcome.state().machines().getFirst().progressMillis());
        assertTrue(mortarOutcome.gains().get("flint") > handOutcome.gains().get("flint"));
    }

    @Test
    void bricksAndFireBricksCanBeFiredFromAFreshGame() {
        GameState state = engine.newState();
        state = engine.selectAction(state, "gather_stone");
        state = advance(state, 32_000);
        assertEquals(8L, state.resources().get("stone"));
        state = engine.selectAction(state, "gather_clay");
        state = advance(state, 9_000);
        assertEquals(3L, state.resources().get("clay"));
        state = engine.build(state, "furnace");
        assertEquals(1L, engine.countBuildings(state, "furnace"));

        state = engine.selectAction(state, "gather_wood");
        state = advance(state, 3_000);
        state = engine.selectAction(state, "gather_sand");
        state = advance(state, 2_500);
        state = engine.selectAction(state, "gather_clay");
        state = advance(state, 6_000);
        state = engine.selectAction(state, "gather_gravel");
        state = advance(state, 2_500);
        assertEquals(1L, state.resources().get("wood"));
        assertEquals(1L, state.resources().get("sand"));
        assertEquals(2L, state.resources().get("clay"));
        assertEquals(1L, state.resources().get("gravel"));

        state = engine.setMachineRecipe(state, "furnace#1", "furnace_brick");
        AdvanceOutcome brickOutcome = engine.advance(state, 3_000);
        state = brickOutcome.state();
        assertEquals(2L, brickOutcome.gains().get("brick"));
        assertEquals(2L, state.resources().get("brick"));
        assertEquals(2L, state.resources().get("gravel"));
        assertEquals(0L, state.resources().getOrDefault("clay", 0L));
        assertEquals(0L, state.resources().getOrDefault("sand", 0L));
        assertEquals(0L, state.resources().getOrDefault("wood", 0L));
        assertEquals(500, state.actionProgressMillis());

        state = engine.selectAction(state, "gather_wood");
        state = advance(state, 3_000);
        state = engine.selectAction(state, "gather_sand");
        state = advance(state, 2_500);
        state = engine.selectAction(state, "gather_clay");
        state = advance(state, 6_000);
        assertEquals(2L, state.resources().get("clay"));
        assertEquals(1L, state.resources().get("sand"));
        assertEquals(1L, state.resources().get("wood"));
        assertEquals(2L, state.resources().get("gravel"));

        state = engine.setMachineRecipe(state, "furnace#1", "furnace_fire_brick");
        AdvanceOutcome fireBrickOutcome = engine.advance(state, 4_000);
        state = fireBrickOutcome.state();
        assertEquals(1L, fireBrickOutcome.gains().get("fire_brick"));
        assertEquals(1L, state.resources().get("fire_brick"));
        assertEquals(2L, state.resources().get("brick"));
        assertEquals(1L, state.resources().get("gravel"));
        assertEquals(1L, state.resources().get("clay"));
        assertEquals(0L, state.resources().getOrDefault("sand", 0L));
        assertEquals(0L, state.resources().getOrDefault("wood", 0L));
        assertFalse(state.machines().getFirst().active());
        assertEquals(1_000, state.actionProgressMillis());
    }
}
